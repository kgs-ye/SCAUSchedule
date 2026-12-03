package edu.scau.schedule.ui

/**
 * 全局统一的 10 套柔和课程配色：(背景色, 深色文字, 强调边框色)
 */
object CoursePalette {
    val schemes: List<Triple<String, String, String>> = listOf(
        Triple("#D5F0DF", "#214F3B", "#60AA82"), // 翠绿
        Triple("#D9EAFB", "#244E72", "#699DCF"), // 晴蓝
        Triple("#FFE2CE", "#743E29", "#D88862"), // 暖橙
        Triple("#E8DFF9", "#54396E", "#A58AC7"), // 丁香紫
        Triple("#CDEEEB", "#185857", "#52AAA5"), // 青碧
        Triple("#FADCE6", "#74364F", "#CC84A1"), // 樱粉
        Triple("#DDE2FA", "#384578", "#909ACA"), // 靛蓝
        Triple("#F9EBBF", "#634A18", "#C3A14F"), // 琥珀黄
        Triple("#D4EFF8", "#215668", "#6BABBE"), // 天青
        Triple("#E6EDCC", "#455726", "#9CB16D")  // 嫩草绿
    )

    fun get(index: Int): Triple<String, String, String> =
        schemes[Math.floorMod(index, schemes.size)]
}
