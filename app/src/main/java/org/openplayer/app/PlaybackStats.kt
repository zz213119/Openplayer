package org.openplayer.app

/** Oynatma ölçümleri: "Hata raporunu kopyala" çıktısına giren mpv bilgisi. */
object PlaybackStats {

    /** Son oynatma özeti (bellekte); uygulama kapanırken [BugReport.notePlayback] ile kalıcılaştırılır. */
    @Volatile var lastReport: String = ""

    /** Rapora giren mpv özellikleri. `vo-drop-frame-count` bu sürümde yok; karşılığı `frame-drop-count`. */
    val PROPERTIES = listOf(
        "mpv-version", "ffmpeg-version", "file-format", "current-vo", "current-ao", "hwdec", "hwdec-current",
        "video-format", "video-params/w", "video-params/h", "video-params/pixelformat",
        "video-params/hw-pixelformat", "video-dec-params/pixelformat", "container-fps", "estimated-vf-fps",
        "decoder-frame-drop-count", "frame-drop-count",
    )

    private val busy = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Özellikleri arka planda okur: her okuma mpv çekirdeğinin kilidini bekler, ana iş parçacığında
     * saniyede 17 okuma yavaş cihazda dokunuşları ve kare çizimini geciktirir. Önceki okuma sürüyorsa atlanır.
     */
    fun update(engine: MpvEngine) {
        if (!busy.compareAndSet(false, true)) return
        Thread({
            try {
                if (!engine.isReleased) lastReport = format(PROPERTIES.associateWith { engine.getProperty(it) })
            } finally {
                busy.set(false)
            }
        }, "mpv-stats").start()
    }

    /** Eksik değer "?" yazılır; yazılım ya da donanım çözme bilgisi `hwdec-current`ten çıkar. */
    fun format(p: Map<String, String?>): String {
        fun v(name: String) = p[name]?.takeIf { it.isNotBlank() } ?: "?"
        val hw = p["hwdec-current"]?.takeIf { it.isNotBlank() }
        val decoding = if (hw == null || hw == "no") "软件" else "硬件: $hw"
        val pixel = listOfNotNull(
            p["video-dec-params/pixelformat"]?.takeIf { it.isNotBlank() },
            p["video-params/hw-pixelformat"]?.takeIf { it.isNotBlank() },
            p["video-params/pixelformat"]?.takeIf { it.isNotBlank() },
        ).distinct().joinToString(" / ").ifBlank { "?" }
        return buildString {
            append("Motor: ").append(v("mpv-version")).append(" · FFmpeg ").append(v("ffmpeg-version")).append('\n')
            append("文件格式: ").append(v("file-format")).append('\n')
            append("视频: ").append(v("video-format")).append(' ')
                .append(v("video-params/w")).append('x').append(v("video-params/h"))
                .append(" · ").append(pixel).append('\n')
            append("解码器: ").append(decoding).append(" (请求: ").append(v("hwdec")).append(")\n")
            append("输出: ").append(v("current-vo")).append(" · 音频: ").append(v("current-ao")).append('\n')
            append("帧率: 文件 ").append(v("container-fps")).append(" · 实测 ").append(v("estimated-vf-fps")).append('\n')
            append("丢帧: 解码器 ").append(v("decoder-frame-drop-count"))
                .append(" · 输出 ").append(v("frame-drop-count")).append('\n')
        }
    }
}
