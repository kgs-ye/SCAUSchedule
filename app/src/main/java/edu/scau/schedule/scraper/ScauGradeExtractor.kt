package edu.scau.schedule.scraper

/**
 * 华南农业大学正方教务 V9.0 成绩提取脚本（兼容校外 WebVPN 前缀）
 */
object ScauGradeExtractor {

    val INJECT_SCRIPT: String = """
        (async function() {
          function send(obj) {
            try {
              if (window.ScauBridge && typeof window.ScauBridge.onExtractResult === 'function') {
                window.ScauBridge.onExtractResult(JSON.stringify(obj));
              }
            } catch (e) {}
          }

          function collectDocs(win, acc) {
            try {
              if (!win || !win.document) return;
              acc.push({ win: win, doc: win.document, href: String(win.location.href || '') });
              var frames = win.frames || [];
              for (var i = 0; i < frames.length; i++) {
                try {
                  var f = frames[i];
                  if (f && f.document) collectDocs(f, acc);
                } catch (e) {}
              }
            } catch (e) {}
          }

          async function tryZhengfangGradeApi(docs) {
            var basePrefix = '';
            for (var i = 0; i < docs.length; i++) {
              var href = docs[i].href;
              var idx = href.indexOf('/jwglxt/');
              if (idx !== -1) {
                basePrefix = href.substring(0, idx);
                break;
              }
            }
            if (!basePrefix) return null;

            var url = basePrefix + '/jwglxt/cjcx/cjcx_cxXsgrcj.html?doType=query&gnmkdm=N305005';
            var body = 'xnm=&xqm=&_search=false&nd=' + Date.now() +
              '&queryModel.showCount=200&queryModel.currentPage=1&queryModel.sortName=&queryModel.sortOrder=asc&time=0';

            try {
              var resp = await fetch(url, {
                method: 'POST',
                credentials: 'include',
                headers: {
                  'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8',
                  'X-Requested-With': 'XMLHttpRequest'
                },
                body: body
              });
              if (!resp.ok) return null;
              var json = JSON.parse(await resp.text());
              var list = json.items || [];
              if (!Array.isArray(list) || list.length === 0) return null;

              var items = list.map(function(it) {
                var xn = it.xnmmc || it.xnm || '';
                var xq = it.xqmmc ? ('第' + it.xqmmc + '学期') : '';
                return {
                  courseName: String(it.kcmc || ''),
                  termName: (xn + ' ' + xq).trim() || '未知学期',
                  credit: String(it.xf || '0'),
                  scoreText: String(it.cj || it.bfzcj || '-'),
                  gpa: it.jd !== undefined && it.jd !== null ? String(it.jd) : '',
                  courseType: String(it.kcxzmc || it.kclbmc || '')
                };
              });
              return { ok: true, items: items };
            } catch (e) {
              return null;
            }
          }

          function tryDomTable(docs) {
            var items = [];
            for (var i = 0; i < docs.length; i++) {
              var doc = docs[i].doc;
              var rows = doc.querySelectorAll('#tabGrid tr.jqgrow');
              for (var r = 0; r < rows.length; r++) {
                var tr = rows[r];
                var getCell = function(aria) {
                  var td = tr.querySelector('td[aria-describedby$="_' + aria + '"]');
                  return td ? td.textContent.trim() : '';
                };
                var name = getCell('kcmc');
                if (!name) continue;
                var xn = getCell('xnmmc');
                var xq = getCell('xqmmc');
                items.push({
                  courseName: name,
                  termName: (xn + (xq ? (' 第' + xq + '学期') : '')).trim() || '未知学期',
                  credit: getCell('xf') || '0',
                  scoreText: getCell('cj') || '-',
                  gpa: getCell('jd') || '',
                  courseType: getCell('kcxzmc') || ''
                });
              }
            }
            return items.length > 0 ? { ok: true, items: items } : null;
          }

          var docs = [];
          collectDocs(window, docs);
          var res = await tryZhengfangGradeApi(docs);
          if (!res) res = tryDomTable(docs);

          if (res) {
            send(res);
          } else {
            send({
              ok: false,
              error: '未检测到成绩数据。请先登录华农教务系统（进入 /jwglxt/ 页面），再点击一键提取成绩。'
            });
          }
        })();
    """.trimIndent()
}
