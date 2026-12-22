package com.watch.app.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Porn9VideoSourceTest {

    @Test
    fun parseVideoList_extractsTitleCoverDurationAndViewKey() {
        val html = """
            <div id="wrapper">
              <div class="container">
                <div class="row">
                  <div class="col-sm-12">
                    <div class="row">
                      <div>
                        <a href="https://91porn.com/view_video.php?viewkey=abc123&page=1">
                          <img class="img-responsive" src="https://img.example.com/1.jpg" />
                          <span class="duration">12:34</span>
                          <span class="video-title">测试视频标题</span>
                        </a>
                        添加时间: 2小时前 热度: 999
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>
        """.trimIndent()

        val result = Porn9VideoSource.parseVideoList(html, "https://91porn.com/", 1)
        assertEquals(1, result.items.size)
        val item = result.items.first()
        assertEquals("测试视频标题", item.title)
        assertEquals("12:34", item.duration)
        assertEquals("https://img.example.com/1.jpg", item.coverUrl)
        assertTrue(item.id.contains("viewkey=abc123"))
    }

    @Test
    fun decodeVideoUrl_decodesStrencode2() {
        val html = """
            <script>
            var vbF0 = strencode2("%3Csource%20src%3D%22https%3A%2F%2Fcdn.example.com%2F12345.mp4%22%20type%3D%22video%2Fmp4%22%3E");
            </script>
        """.trimIndent()

        val url = Porn9VideoSource.decodeVideoUrl(html)
        assertEquals("https://cdn.example.com/12345.mp4", url)
    }
}
