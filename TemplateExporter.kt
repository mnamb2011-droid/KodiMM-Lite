package com.tmmdroid.ultimate.core.sync

import com.tmmdroid.ultimate.core.database.entity.MovieEntity
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TemplateExporter @Inject constructor() {
    private val json = Json { prettyPrint = true }

    fun exportMoviesCsv(movies: List<MovieEntity>): String {
        val sb = StringBuilder("﻿") // UTF-8 BOM for Arabic Excel compatibility
        sb.appendLine("Title,Original Title,Year,Rating,Resolution,Codec,HDR,Audio,Channels,Watched,Genres")
        movies.forEach { m ->
            sb.appendLine(
                listOf(
                    csvEsc(m.title),
                    csvEsc(m.originalTitle),
                    m.year?.toString().orEmpty(),
                    m.primaryRating?.toString().orEmpty(),
                    m.primaryVideoFormat,
                    m.primaryVideoCodec,
                    m.primaryHdrFormat.name,
                    m.primaryAudioCodec,
                    m.primaryAudioChannels,
                    m.watched.toString(),
                    csvEsc(m.genres.joinToString("; "))
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun exportMoviesJson(movies: List<MovieEntity>): String = json.encodeToString(movies)

    fun exportInteractiveHtmlCatalog(movies: List<MovieEntity>): String {
        val rows = movies.joinToString("\n") { m ->
            """
            <tr data-res="${m.primaryVideoFormat}" data-watched="${m.watched}">
              <td><strong>${htmlEsc(m.title)}</strong><br/><small>${htmlEsc(m.originalTitle)}</small></td>
              <td>${m.year ?: ""}</td>
              <td>${m.primaryRating?.let { String.format("%.1f", it) } ?: "-"}</td>
              <td><span class="badge">${m.primaryVideoFormat}</span> <span class="badge">${m.primaryVideoCodec}</span></td>
              <td>${m.primaryAudioCodec} ${m.primaryAudioChannels}</td>
              <td>${if (m.watched) "✓" else "—"}</td>
            </tr>
            """.trimIndent()
        }
        return """
        <!DOCTYPE html>
        <html lang="ar" dir="rtl">
        <head>
          <meta charset="UTF-8"/>
          <title>TMM-Droid Ultimate Catalog</title>
          <style>
            body { font-family: system-ui, sans-serif; background: #0f172a; color: #e2e8f0; margin: 24px; }
            .bar { display: flex; gap: 12px; margin-bottom: 16px; flex-wrap: wrap; }
            input, select { padding: 10px 14px; border-radius: 8px; border: 1px solid #334155; background: #1e293b; color: #fff; }
            table { width: 100%; border-collapse: collapse; background: #1e293b; border-radius: 12px; overflow: hidden; }
            th, td { padding: 12px; border-bottom: 1px solid #334155; text-align: right; }
            th { background: #020617; color: #38bdf8; }
            .badge { background: #0369a1; padding: 2px 8px; border-radius: 6px; font-size: 12px; }
          </style>
        </head>
        <body>
          <h1>TMM-Droid Ultimate — كتالوج المكتبة (${movies.size})</h1>
          <div class="bar">
            <input id="q" placeholder="ابحث بالعنوان..." oninput="filterRows()"/>
            <select id="res" onchange="filterRows()">
              <option value="">كل الدقات</option>
              <option value="2160p">2160p (4K)</option>
              <option value="1080p">1080p</option>
              <option value="720p">720p</option>
            </select>
          </div>
          <table>
            <thead><tr><th>الفيلم</th><th>السنة</th><th>التقييم</th><th>الفيديو</th><th>الصوت</th><th>مشاهدة</th></tr></thead>
            <tbody id="rows">$rows</tbody>
          </table>
          <script>
            function filterRows() {
              const q = document.getElementById('q').value.toLowerCase();
              const res = document.getElementById('res').value;
              document.querySelectorAll('#rows tr').forEach(tr => {
                const txt = tr.innerText.toLowerCase();
                const okQ = !q || txt.includes(q);
                const okR = !res || tr.dataset.res === res;
                tr.style.display = (okQ && okR) ? '' : 'none';
              });
            }
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    private fun csvEsc(s: String): String = "\"${s.replace("\"", "\"\"")}\""
    private fun htmlEsc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}
