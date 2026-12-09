(() => {
    const curlInput = document.getElementById('curlInput');
    const clientTypeSelect = document.getElementById('clientType');
    const packageNameInput = document.getElementById('packageName');
    const classNameInput = document.getElementById('className');
    const methodNameInput = document.getElementById('methodName');
    const includeCommentsCb = document.getElementById('includeComments');
    const encapsulateParamsCb = document.getElementById('encapsulateParams');
    const enableVerifyCb = document.getElementById('enableVerify');

    const convertBtn = document.getElementById('convertBtn');
    const parseBtn = document.getElementById('parseBtn');
    const clearBtn = document.getElementById('clearBtn');
    const copyBtn = document.getElementById('copyBtn');
    const downloadBtn = document.getElementById('downloadBtn');

    const errorBanner = document.getElementById('errorBanner');
    const sampleBar = document.getElementById('sampleBar');
    const fileTabs = document.getElementById('fileTabs');
    const depsBox = document.getElementById('depsBox');
    const codeOutput = document.getElementById('codeOutput');
    const verifyPill = document.getElementById('verifyPill');
    const verifySummary = document.getElementById('verifySummary');
    const verifyList = document.getElementById('verifyList');
    const irBadges = document.getElementById('irBadges');
    const irOutput = document.getElementById('irOutput');
    const docsContent = document.getElementById('docsContent');
    const runtimeBadge = document.getElementById('runtimeBadge');

    let currentFiles = [];
    let activeFileIndex = 0;

    // Tab switching
    document.querySelectorAll('.tab').forEach(btn => {
        btn.addEventListener('click', () => {
            document.querySelectorAll('.tab').forEach(t => t.classList.remove('active'));
            document.querySelectorAll('.tab-content').forEach(c => c.classList.remove('active'));
            btn.classList.add('active');
            document.getElementById('tab-' + btn.dataset.tab).classList.add('active');
        });
    });

    function showError(msg) {
        errorBanner.textContent = msg;
        errorBanner.classList.remove('hidden');
    }

    function clearError() {
        errorBanner.classList.add('hidden');
        errorBanner.textContent = '';
    }

    async function init() {
        try {
            const [clientsRes, samplesRes, capsRes] = await Promise.all([
                fetch('/api/v1/clients'),
                fetch('/api/v1/samples'),
                fetch('/api/v1/capabilities')
            ]);

            const clients = await clientsRes.json();
            clientTypeSelect.innerHTML = '';
            clients.forEach(c => {
                const opt = document.createElement('option');
                opt.value = c.code;
                opt.textContent = `${c.displayName} — ${c.description}`;
                clientTypeSelect.appendChild(opt);
            });

            const samples = await samplesRes.json();
            sampleBar.innerHTML = '';
            samples.forEach((s, idx) => {
                const btn = document.createElement('button');
                btn.type = 'button';
                btn.className = 'sample-chip';
                btn.textContent = s.name;
                btn.title = s.description;
                btn.addEventListener('click', () => {
                    curlInput.value = s.curl;
                    clearError();
                });
                sampleBar.appendChild(btn);
                if (idx === 0) {
                    curlInput.value = s.curl;
                }
            });

            const caps = await capsRes.json();
            if (caps.runtime && caps.runtime.javaVersion) {
                runtimeBadge.textContent = `JDK ${caps.runtime.javaVersion}`;
            }
            renderDocs(caps);
        } catch (err) {
            showError('初始化元数据失败：' + err.message);
        }
    }

    function renderDocs(caps) {
        const syntaxLabels = {
            methods: 'HTTP 方法',
            urlAndQuery: 'URL 与查询参数',
            headersAndCookies: '请求头与 Cookie',
            body: '请求体类型',
            auth: '认证方式',
            options: '网络与客户端选项',
            shellDialects: 'Shell 语法方言'
        };
        let html = '';
        if (caps.supportedSyntax) {
            html += '<div class="doc-section"><h3>支持的 cURL 语法范围</h3><ul>';
            Object.entries(caps.supportedSyntax).forEach(([k, list]) => {
                html += `<li><strong>${syntaxLabels[k] || k}：</strong>${list.join('、')}</li>`;
            });
            html += '</ul></div>';
        }
        if (caps.verificationLayers) {
            html += '<div class="doc-section"><h3>三层转换准确性校验机制</h3><ul>';
            caps.verificationLayers.forEach(v => {
                html += `<li><strong>${v.layer}：</strong>${v.description}</li>`;
            });
            html += '</ul></div>';
        }
        html += `<div class="doc-section"><h3>REST API 契约</h3><ul>
            <li><code>POST /api/v1/convert</code> — 输入 <code>ConvertRequest</code>，输出生成源码、依赖清单、解析 IR 与三层校验报告</li>
            <li><code>POST /api/v1/parse</code> — 仅解析 cURL 并返回 <code>CurlRequestSpec</code> 中间表示</li>
            <li><code>GET /api/v1/clients</code> / <code>GET /api/v1/samples</code> / <code>GET /api/v1/capabilities</code></li>
        </ul></div>`;
        docsContent.innerHTML = html;
    }

    async function runConvert() {
        clearError();
        const curl = curlInput.value.trim();
        if (!curl) {
            showError('请先输入 cURL 命令');
            return;
        }
        convertBtn.disabled = true;
        convertBtn.textContent = '转换与校验中...';

        try {
            const payload = {
                curl,
                clientType: clientTypeSelect.value,
                packageName: packageNameInput.value.trim(),
                className: classNameInput.value.trim(),
                methodName: methodNameInput.value.trim(),
                includeComments: includeCommentsCb.checked,
                encapsulateParams: encapsulateParamsCb.checked,
                verify: enableVerifyCb.checked
            };
            const res = await fetch('/api/v1/convert', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });
            const data = await res.json();
            if (!res.ok) {
                showError(data.message || '转换失败');
                return;
            }
            renderCodeResult(data);
            renderVerification(data.verification);
            renderIr(data.parsedSpec);
        } catch (err) {
            showError('请求异常：' + err.message);
        } finally {
            convertBtn.disabled = false;
            convertBtn.textContent = '转换并校验 (Ctrl + Enter)';
        }
    }

    async function runParseOnly() {
        clearError();
        const curl = curlInput.value.trim();
        if (!curl) {
            showError('请先输入 cURL 命令');
            return;
        }
        try {
            const res = await fetch('/api/v1/parse', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ curl })
            });
            const data = await res.json();
            if (!res.ok) {
                showError(data.message || '解析失败');
                return;
            }
            renderIr(data);
            document.querySelector('.tab[data-tab="ir"]').click();
        } catch (err) {
            showError('请求异常：' + err.message);
        }
    }

    function renderCodeResult(data) {
        currentFiles = data.files || [];
        activeFileIndex = 0;

        if (data.requiredDependencies && data.requiredDependencies.length > 0) {
            depsBox.textContent = '所需依赖：' + data.requiredDependencies.join('  |  ');
            depsBox.classList.remove('hidden');
        } else {
            depsBox.classList.add('hidden');
        }

        renderFileTabs();
        showFile(0);
    }

    function renderFileTabs() {
        fileTabs.innerHTML = '';
        currentFiles.forEach((f, idx) => {
            const btn = document.createElement('button');
            btn.type = 'button';
            btn.className = 'file-tab' + (idx === activeFileIndex ? ' active' : '');
            btn.innerHTML = `${escapeHtml(f.fileName)}<span class="role-tag">[${escapeHtml(f.role)}]</span>`;
            btn.addEventListener('click', () => showFile(idx));
            fileTabs.appendChild(btn);
        });
        copyBtn.disabled = currentFiles.length === 0;
        downloadBtn.disabled = currentFiles.length === 0;
    }

    function showFile(idx) {
        if (!currentFiles[idx]) return;
        activeFileIndex = idx;
        codeOutput.textContent = currentFiles[idx].content;
        Array.from(fileTabs.children).forEach((el, i) => {
            el.classList.toggle('active', i === idx);
        });
    }

    function renderVerification(report) {
        if (!report) {
            verifyPill.classList.add('hidden');
            verifySummary.innerHTML = '<p class="empty-hint">本次转换未开启校验。</p>';
            verifyList.innerHTML = '';
            return;
        }
        verifyPill.classList.remove('hidden', 'pill-pass', 'pill-fail');
        verifyPill.classList.add(report.overallPassed ? 'pill-pass' : 'pill-fail');
        verifyPill.textContent = report.overallPassed ? 'PASS' : 'FAIL';

        const loopbackText = report.loopbackPassed === null || report.loopbackPassed === undefined
            ? '<span class="status-skip">已跳过</span>'
            : (report.loopbackPassed ? '<span class="status-pass">通过</span>' : '<span class="status-fail">未通过</span>');

        verifySummary.innerHTML = `
            <div class="stat-card">
                <div class="label">Layer 1 · JDK 25 内存编译</div>
                <div class="value ${report.compilePassed ? 'status-pass' : 'status-fail'}">${report.compilePassed ? '通过' : '失败'}</div>
            </div>
            <div class="stat-card">
                <div class="label">Layer 2 · 语义一致性比对</div>
                <div class="value ${report.semanticPassed ? 'status-pass' : 'status-fail'}">${report.semanticPassed ? '通过' : '失败'}</div>
            </div>
            <div class="stat-card">
                <div class="label">Layer 3 · 本地回环实发抓包</div>
                <div class="value">${loopbackText}</div>
            </div>
        `;

        verifyList.innerHTML = (report.checks || []).map(chk => `
            <div class="check-item ${chk.passed ? '' : 'failed'}">
                <div class="check-head">
                    <span>${chk.passed ? '✔' : '✘'} ${escapeHtml(chk.name)}</span>
                    <span class="layer-badge">${escapeHtml(chk.layer)}</span>
                </div>
                <div class="check-msg">${escapeHtml(chk.message || '')}</div>
                ${chk.detail ? `<div class="check-detail">${escapeHtml(chk.detail)}</div>` : ''}
            </div>
        `).join('');
    }

    function renderIr(spec) {
        if (!spec) return;
        const badges = [
            `方法: ${spec.method}`,
            `主机: ${spec.host}`,
            `路径: ${spec.path}`,
            `认证: ${spec.auth ? spec.auth.type : 'NONE'}`,
            `请求体: ${spec.body ? spec.body.type : 'NONE'}`,
            `Query: ${(spec.queryParams || []).length}`,
            `Header: ${(spec.headers || []).length}`
        ];
        irBadges.innerHTML = badges.map(b => `<span class="badge">${escapeHtml(b)}</span>`).join('');
        irOutput.textContent = JSON.stringify(spec, null, 2);
    }

    function escapeHtml(str) {
        return String(str)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;');
    }

    convertBtn.addEventListener('click', runConvert);
    parseBtn.addEventListener('click', runParseOnly);
    clearBtn.addEventListener('click', () => {
        curlInput.value = '';
        clearError();
    });

    copyBtn.addEventListener('click', async () => {
        const f = currentFiles[activeFileIndex];
        if (!f) return;
        await navigator.clipboard.writeText(f.content);
        const orig = copyBtn.textContent;
        copyBtn.textContent = '已复制 ✔';
        setTimeout(() => copyBtn.textContent = orig, 1500);
    });

    downloadBtn.addEventListener('click', () => {
        const f = currentFiles[activeFileIndex];
        if (!f) return;
        const blob = new Blob([f.content], { type: 'text/x-java-source;charset=utf-8' });
        const url = URL.createObjectURL(blob);
        const a = document.createElement('a');
        a.href = url;
        a.download = f.fileName;
        a.click();
        URL.revokeObjectURL(url);
    });

    curlInput.addEventListener('keydown', (e) => {
        if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
            runConvert();
        }
    });

    init();
})();
