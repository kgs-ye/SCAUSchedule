package edu.scau.schedule.scraper

/**
 * 注入到教务 WebView 的三层课表提取脚本：
 * 1. 正方 V9.0 同源 JSON 接口 (/jwglxt/kbcx/xskbcx_cxXsgrkb.html)，兼容 WebVPN URL 前缀
 * 2. 正方 DOM 表格 (#kbgrid_table_0 / #ylkbTable / .timetable_con)
 * 3. 强智教务 DOM 表格 (#kbtable / .kbcontent)
 */
object ScauScheduleExtractor {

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

          function guessTermParams(docs) {
            var xnm = '';
            var xqm = '';
            for (var i = 0; i < docs.length; i++) {
              var d = docs[i].doc;
              var elXnm = d.querySelector('#xnm, select[name="xnm"], input[name="xnm"]');
              var elXqm = d.querySelector('#xqm, select[name="xqm"], input[name="xqm"]');
              if (elXnm && elXnm.value && !xnm) xnm = String(elXnm.value).trim();
              if (elXqm && elXqm.value && !xqm) xqm = String(elXqm.value).trim();
            }
            if (!xnm || !xqm) {
              var now = new Date();
              var y = now.getFullYear();
              var m = now.getMonth() + 1;
              if (m >= 8) {
                xnm = xnm || String(y);
                xqm = xqm || '3';
              } else if (m === 1) {
                xnm = xnm || String(y - 1);
                xqm = xqm || '3';
              } else {
                xnm = xnm || String(y - 1);
                xqm = xqm || '12';
              }
            }
            return { xnm: xnm, xqm: xqm };
          }

          function formatZfTerm(xnm, xqm) {
            var y = parseInt(xnm, 10);
            var termLabel = (xqm === '3') ? '第1学期' : (xqm === '12' ? '第2学期' : '第3学期');
            return isNaN(y) ? '华南农业大学' : (y + '-' + (y + 1) + '学年 ' + termLabel);
          }

          // 策略 1：正方 V9.0 同源接口直拉（自动适配 WebVPN 前缀）
          async function tryZhengfangApi(docs) {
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

            var params = guessTermParams(docs);
            var url = basePrefix + '/jwglxt/kbcx/xskbcx_cxXsgrkb.html?gnmkdm=N2151';
            var body = 'xnm=' + encodeURIComponent(params.xnm) + '&xqm=' + encodeURIComponent(params.xqm) + '&kzlx=ck';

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
              var text = await resp.text();
              var json = JSON.parse(text);
              var list = json.kbList || [];
              if (!Array.isArray(list) || list.length === 0) return null;

              var courses = list.map(function(item) {
                return {
                  name: item.kcmc || '',
                  teacher: item.xm || '',
                  room: item.cdmc || '',
                  day: String(item.xqj || item.xqjmc || ''),
                  sections: String(item.jcs || item.jcor || ''),
                  weeksText: String(item.zcd || '')
                };
              });
              var xsxx = json.xsxx || {};
              var termName = (xsxx.XNMC && xsxx.XQMMC)
                ? (xsxx.XNMC + '学年 第' + xsxx.XQMMC + '学期')
                : formatZfTerm(params.xnm, params.xqm);
              return { ok: true, source: 'zf_api', termName: termName, courses: courses };
            } catch (e) {
              return null;
            }
          }

          // 策略 2：正方 DOM 表格解析
          function tryZhengfangDom(docs) {
            var courses = [];
            for (var i = 0; i < docs.length; i++) {
              var doc = docs[i].doc;
              var table = doc.querySelector('#kbgrid_table_0, #ylkbTable');
              if (!table) continue;

              var cells = table.querySelectorAll('td[id]');
              for (var c = 0; c < cells.length; c++) {
                var td = cells[c];
                var idMatch = String(td.id || '').match(/^(\d+)-(\d+)$/);
                if (!idMatch) continue;
                var day = parseInt(idMatch[1], 10);
                var startSec = parseInt(idMatch[2], 10);
                var blocks = td.querySelectorAll('.timetable_con');
                for (var b = 0; b < blocks.length; b++) {
                  var block = blocks[b];
                  var titleEl = block.querySelector('.title');
                  var name = titleEl ? titleEl.textContent.trim() : '';
                  var ps = block.querySelectorAll('p');
                  var weeksText = '';
                  var sectionsText = startSec + '-' + startSec;
                  var room = '';
                  var teacher = '';
                  for (var p = 0; p < ps.length; p++) {
                    var t = ps[p].textContent.trim();
                    var titleAttr = (ps[p].querySelector('span[title]') || {}).title || '';
                    if (titleAttr.indexOf('节/周') !== -1 || t.indexOf('周') !== -1) {
                      var secM = t.match(/\((\d+-\d+)节\)/);
                      if (secM) sectionsText = secM[1];
                      weeksText = t.replace(/\(\d+-\d+节\)/, '').trim();
                    } else if (titleAttr.indexOf('上课地点') !== -1) {
                      room = t;
                    } else if (titleAttr.indexOf('教师') !== -1) {
                      teacher = t;
                    }
                  }
                  if (name) {
                    courses.push({
                      name: name,
                      teacher: teacher,
                      room: room,
                      day: String(day),
                      sections: sectionsText,
                      weeksText: weeksText
                    });
                  }
                }
              }
            }
            if (courses.length > 0) {
              return { ok: true, source: 'zf_dom', termName: '华南农业大学', courses: courses };
            }
            return null;
          }

          // 策略 3：强智教务 DOM 表格解析
          function tryQiangzhiDom(docs) {
            var courses = [];
            for (var i = 0; i < docs.length; i++) {
              var doc = docs[i].doc;
              var table = doc.querySelector('#kbtable');
              if (!table) continue;

              var rows = table.querySelectorAll('tr');
              for (var r = 1; r < rows.length; r++) {
                var tds = rows[r].querySelectorAll('td');
                for (var col = 0; col < tds.length && col < 7; col++) {
                  var box = tds[col].querySelector('div.kbcontent') || tds[col];
                  var html = box.innerHTML || '';
                  if (!html || html.replace(/&nbsp;|\s/g, '') === '') continue;

                  var parts = html.split(/-{5,}|<br\s*\/?>\s*-{3,}/i);
                  for (var k = 0; k < parts.length; k++) {
                    var tmp = doc.createElement('div');
                    tmp.innerHTML = parts[k];
                    var teacherEl = tmp.querySelector('font[title="老师"], font[title="教师"]');
                    var weekEl = tmp.querySelector('font[title*="周次"]');
                    var roomEl = tmp.querySelector('font[title="教室"]');
                    var teacher = teacherEl ? teacherEl.textContent.trim() : '';
                    var weekRaw = weekEl ? weekEl.textContent.trim() : '';
                    var room = roomEl ? roomEl.textContent.trim() : '';

                    var firstLine = (tmp.innerText || tmp.textContent || '').split('\n')[0].trim();
                    if (!firstLine) continue;

                    var secMatch = weekRaw.match(/\[(\d+(?:-\d+)?)节?\]/);
                    var secText = secMatch ? secMatch[1] : ((r * 2 - 1) + '-' + (r * 2));
                    var weeksText = weekRaw.replace(/\[[^\]]+\]/g, '').trim();

                    courses.push({
                      name: firstLine,
                      teacher: teacher,
                      room: room,
                      day: String(col + 1),
                      sections: secText,
                      weeksText: weeksText
                    });
                  }
                }
              }
            }
            if (courses.length > 0) {
              return { ok: true, source: 'qz_dom', termName: '华南农业大学', courses: courses };
            }
            return null;
          }

          var docs = [];
          collectDocs(window, docs);

          var res = await tryZhengfangApi(docs);
          if (!res) res = tryZhengfangDom(docs);
          if (!res) res = tryQiangzhiDom(docs);

          if (res) {
            send(res);
          } else {
            send({
              ok: false,
              error: '未在当前页面检测到课表。请先登录华农教务系统，进入「学生课表查询」页面看到课表后再点提取。'
            });
          }
        })();
    """.trimIndent()
}
