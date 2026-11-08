/*
 * ONZ 어드민 공용 위젯 — 비개발자가 URL·좌표·JSON 을 몰라도 콘텐츠를 올릴 수 있게.
 *   [data-upload]         사진 선택 → 서버 업로드 → 숨은 URL 칸 채우기 + 미리보기
 *   [data-insert-image]   본문(마크다운)에 사진 올려 넣기
 *   [data-insert-bar]     본문에 바 카드 넣기 ([[바:slug]])
 *   [data-geocode]        주소로 위도·경도 찾기
 *   [data-chips]          태그 고르기 + 직접 추가
 */
(function () {
    function ctx() {
        var m = document.querySelector('meta[name="ctx"]');
        return m ? m.getAttribute('content') : '/';
    }
    function csrfHeaders() {
        var t = document.querySelector('meta[name="_csrf"]');
        var h = document.querySelector('meta[name="_csrf_header"]');
        var out = {};
        if (t && h) out[h.getAttribute('content')] = t.getAttribute('content');
        return out;
    }
    function upload(file, subdir) {
        var fd = new FormData();
        fd.append('file', file);
        fd.append('subdir', subdir || 'misc');
        return fetch(ctx() + 'admin/uploads', {method: 'POST', body: fd, headers: csrfHeaders(), credentials: 'same-origin'})
            .then(function (r) { return r.json().then(function (j) { return {ok: r.ok, body: j}; }); })
            .then(function (res) {
                if (!res.ok || !res.body.url) throw new Error(res.body.error || '업로드에 실패했어요');
                return res.body.url;
            });
    }
    function pickFile(cb) {
        var input = document.createElement('input');
        input.type = 'file';
        input.accept = 'image/jpeg,image/png,image/webp';
        input.onchange = function () { if (input.files && input.files[0]) cb(input.files[0]); };
        input.click();
    }
    function insertAtCursor(ta, text) {
        var s = ta.selectionStart || ta.value.length, e = ta.selectionEnd || s;
        ta.value = ta.value.slice(0, s) + text + ta.value.slice(e);
        ta.focus();
        ta.selectionStart = ta.selectionEnd = s + text.length;
    }

    function initUpload(box) {
        var form = box.closest('form');
        var target = form.querySelector('[name="' + box.dataset.target + '"]');
        var img = document.createElement('img');
        img.className = 'preview';
        var btn = document.createElement('button');
        btn.type = 'button';
        btn.className = 'ghost';
        btn.textContent = '사진 선택';
        var clear = document.createElement('button');
        clear.type = 'button';
        clear.className = 'ghost';
        clear.textContent = '지우기';
        var status = document.createElement('span');
        status.className = 'muted';
        function render() {
            if (target.value) { img.src = target.value; img.style.display = 'block'; clear.style.display = ''; }
            else { img.style.display = 'none'; clear.style.display = 'none'; }
        }
        btn.onclick = function () {
            pickFile(function (file) {
                status.textContent = ' 올리는 중…';
                upload(file, box.dataset.subdir).then(function (url) {
                    target.value = url; status.textContent = ' 올렸어요'; render();
                }).catch(function (e) { status.textContent = ' ⚠️ ' + e.message; });
            });
        };
        clear.onclick = function () { target.value = ''; status.textContent = ''; render(); };
        box.append(img, btn, document.createTextNode(' '), clear, status);
        render();
    }

    function initInsertImage(btn) {
        btn.addEventListener('click', function () {
            var ta = btn.closest('form').querySelector('[name="' + btn.dataset.insertImage + '"]');
            pickFile(function (file) {
                var old = btn.textContent;
                btn.textContent = '올리는 중…';
                upload(file, 'articles').then(function (url) {
                    // 설명은 사진 바로 아래 줄에 *기울임* 으로 쓰면 된다 (폼 아래 '쓰는 법' 참고). 자리표시 문구는 넣지 않는다 — 안 지우면 그대로 공개되므로.
                    insertAtCursor(ta, '\n![](' + url + ')\n\n');
                }).catch(function (e) { alert(e.message); })
                  .finally(function () { btn.textContent = old; });
            });
        });
    }

    function initInsertBar(sel) {
        sel.addEventListener('change', function () {
            if (!sel.value) return;
            var ta = sel.closest('form').querySelector('[name="' + sel.dataset.insertBar + '"]');
            insertAtCursor(ta, '\n[[바:' + sel.value + ']]\n\n');
            sel.value = '';
        });
    }

    function initGeocode(btn) {
        btn.addEventListener('click', function () {
            var form = btn.closest('form');
            var addr = form.querySelector('[name="address"]').value.trim();
            var out = form.querySelector('[data-geocode-result]');
            if (!addr) { out.textContent = '주소를 먼저 입력해 주세요'; return; }
            out.textContent = '찾는 중…';
            fetch(ctx() + 'admin/geocode?q=' + encodeURIComponent(addr), {credentials: 'same-origin'})
                .then(function (r) { return r.json(); })
                .then(function (j) {
                    if (!j.lat) { out.textContent = '⚠️ ' + (j.error || '좌표를 찾지 못했어요. 주소를 도로명으로 바꿔 보세요'); return; }
                    form.querySelector('[name="lat"]').value = j.lat;
                    form.querySelector('[name="lng"]').value = j.lng;
                    out.innerHTML = '';
                    var a = document.createElement('a');
                    a.href = 'https://map.kakao.com/link/map/' + encodeURIComponent(addr) + ',' + j.lat + ',' + j.lng;
                    a.target = '_blank';
                    a.textContent = '지도에서 확인 ↗';
                    out.append('찾았어요: ' + (j.label || addr) + ' ', a);
                })
                .catch(function () { out.textContent = '⚠️ 좌표 찾기에 실패했어요'; });
        });
    }

    function initChips(box) {
        var name = box.dataset.chips;
        var input = box.querySelector('input[type="text"]');
        var add = box.querySelector('button');
        var list = box.querySelector('.chiplist');
        add.addEventListener('click', function () {
            var v = input.value.trim();
            if (!v) return;
            var exists = Array.prototype.some.call(list.querySelectorAll('input'), function (c) {
                if (c.value === v) { c.checked = true; return true; }
                return false;
            });
            if (!exists) {
                var label = document.createElement('label');
                label.className = 'chip';
                var cb = document.createElement('input');
                cb.type = 'checkbox'; cb.name = name; cb.value = v; cb.checked = true;
                label.append(cb, ' ' + v);
                list.append(label);
            }
            input.value = '';
        });
        input.addEventListener('keydown', function (e) { if (e.key === 'Enter') { e.preventDefault(); add.click(); } });
    }

    /** 사이드바에서 지금 화면의 메뉴를 표시한다 (가장 길게 맞는 주소). */
    function markSidebar() {
        var path = location.pathname.replace(/\/$/, '');
        if (/\/admin\/cocktail\/(detail|steps)/.test(path) || /\/admin\/cocktails?\/\d+/.test(path)) path = path.replace(/\/admin\/cocktail.*/, '/admin/cocktails');
        if (/\/admin\/magazine/.test(path)) path = path.replace(/\/admin\/magazine.*/, '/admin/news');
        var best = null, bestLen = -1;
        document.querySelectorAll('.sidebar__group a[href]').forEach(function (a) {
            var href = a.getAttribute('href').replace(/\/$/, '');
            if ((path === href || path.indexOf(href + '/') === 0) && href.length > bestLen) { best = a; bestLen = href.length; }
        });
        if (best) best.setAttribute('aria-current', 'page');
    }

    /** 글 편집기: 서식 버튼 + 미리보기. 저장되는 건 마크다운 그대로다(서버가 블록으로 바꾼다). */
    function initEditor(ed) {
        var ta = ed.querySelector('textarea');
        var preview = ed.querySelector('.editor__preview');
        var barNames = {};
        ed.querySelectorAll('[data-insert-bar] option').forEach(function (o) { if (o.value) barNames[o.value] = o.textContent; });

        ed.querySelectorAll('[data-wrap]').forEach(function (b) {
            b.addEventListener('click', function () {
                var s = ta.selectionStart, e = ta.selectionEnd, sel = ta.value.slice(s, e);
                var kind = b.dataset.wrap, out;
                if (kind === 'bold') out = '**' + (sel || '굵게 할 말') + '**';
                else {
                    var lineStart = ta.value.lastIndexOf('\n', s - 1) + 1;
                    var prefix = kind === 'heading' ? '## ' : '> ';
                    ta.value = ta.value.slice(0, lineStart) + prefix + ta.value.slice(lineStart);
                    ta.focus(); ta.selectionStart = ta.selectionEnd = e + prefix.length;
                    return;
                }
                ta.value = ta.value.slice(0, s) + out + ta.value.slice(e);
                ta.focus(); ta.selectionStart = s + 2; ta.selectionEnd = s + out.length - 2;
            });
        });

        function esc(t) { return t.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;'); }
        function inline(t) { return esc(t).replace(/\*\*(.+?)\*\*/g, '<strong>$1</strong>'); }
        function render(md) {
            var lines = md.replace(/\r\n/g, '\n').split('\n'), html = [], i = 0, para = [];
            function flush() { if (para.length) { html.push('<p>' + inline(para.join(' ')) + '</p>'); para = []; } }
            while (i < lines.length) {
                var l = lines[i].trim(), m;
                if (!l) { flush(); i++; continue; }
                if ((m = l.match(/^#{2,4}\s+(.*)$/))) { flush(); html.push('<h2>' + inline(m[1]) + '</h2>'); i++; continue; }
                if ((m = l.match(/^\[\[바:([a-z0-9-]+)]]$/))) {
                    flush(); html.push('<div class="bar-card"><div><b>' + esc(barNames[m[1]] || m[1]) + '</b><span class="muted">앱에서 누르면 바 페이지로 가요</span></div></div>'); i++; continue;
                }
                if ((m = l.match(/^!\[[^\]]*]\(([^)\s]+)\)$/))) {
                    flush(); var cap = '';
                    var next = (lines[i + 1] || '').trim(), c = next.match(/^\*([^*].*)\*$/);
                    if (c) { cap = '<figcaption>' + esc(c[1]) + '</figcaption>'; i++; }
                    html.push('<figure><img src="' + esc(m[1]) + '" alt="">' + cap + '</figure>'); i++; continue;
                }
                if (l.charAt(0) === '>') {
                    flush(); var q = [];
                    while (i < lines.length && lines[i].trim().charAt(0) === '>') { q.push(lines[i].trim().replace(/^>\s?/, '')); i++; }
                    var cite = '', last = q[q.length - 1] || '', cm = last.match(/^[(（](.*)[)）]$/);
                    if (cm && q.length > 1) { q.pop(); cite = '<cite>' + esc(cm[1]) + '</cite>'; }
                    html.push('<blockquote>' + inline(q.join(' ')) + cite + '</blockquote>'); continue;
                }
                para.push(l); i++;
            }
            flush();
            return html.join('') || '<p class="empty">본문이 비어 있어요.</p>';
        }

        ed.querySelectorAll('[data-view]').forEach(function (tab) {
            tab.addEventListener('click', function (ev) {
                ev.preventDefault();
                var showPreview = tab.dataset.view === 'preview';
                ed.querySelectorAll('[data-view]').forEach(function (t) { t.setAttribute('aria-current', t === tab ? 'true' : 'false'); });
                if (showPreview) preview.innerHTML = render(ta.value);
                preview.hidden = !showPreview; ta.hidden = showPreview;
            });
        });
    }

    function init(root) {
        markSidebar();
        root.querySelectorAll('[data-editor]').forEach(initEditor);
        root.querySelectorAll('[data-upload]').forEach(initUpload);
        root.querySelectorAll('[data-insert-image]').forEach(initInsertImage);
        root.querySelectorAll('[data-insert-bar]').forEach(initInsertBar);
        root.querySelectorAll('[data-geocode]').forEach(initGeocode);
        root.querySelectorAll('[data-chips]').forEach(initChips);
    }
    document.addEventListener('DOMContentLoaded', function () { init(document); });

    // 저장 버튼 연타로 같은 글·바가 두 번 생기지 않게: htmx 요청 중에는 그 폼의 제출 버튼을 잠근다.
    document.addEventListener('htmx:beforeRequest', function (e) {
        var form = e.detail.elt && e.detail.elt.closest ? e.detail.elt.closest('form') : null;
        if (!form) return;
        if (form.dataset.busy === '1') { e.preventDefault(); return; }
        form.dataset.busy = '1';
        form.querySelectorAll('button[type=submit]').forEach(function (b) { b.disabled = true; });
    });
    document.addEventListener('htmx:afterRequest', function (e) {
        var form = e.detail.elt && e.detail.elt.closest ? e.detail.elt.closest('form') : null;
        if (!form) return;
        form.dataset.busy = '';
        form.querySelectorAll('button[type=submit]').forEach(function (b) { b.disabled = false; });
    });
})();
