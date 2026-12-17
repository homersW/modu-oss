package com.iread.feature.settings

interface DataMaintenancePort {

    suspend fun annotationCount(): Int

    suspend fun clearAnnotations(): Int

    suspend fun sessionCount(): Int

    suspend fun clearSessions(): Int
}

fun dangerResultMessage(action: DangerAction, deleted: Int): String = when (action) {
    DangerAction.ANNOTATIONS ->
        if (deleted > 0) "已删除 $deleted 条书签与笔记" else "没有可删除的标注"
    DangerAction.SESSIONS ->
        if (deleted > 0) "已清空 $deleted 条阅读记录" else "没有可清空的统计"
}

enum class DangerAction(val title: String, val subtitle: String) {
    ANNOTATIONS(
        title = "清理全部标注",
        subtitle = "删除所有书签与笔记，不影响书籍与阅读进度",
    ),
    SESSIONS(
        title = "清空阅读统计",
        subtitle = "删除全部阅读时长记录，不影响书籍、进度与「已读完」",
    ),
}

suspend fun DataMaintenancePort.countOf(action: DangerAction): Int = when (action) {
    DangerAction.ANNOTATIONS -> annotationCount()
    DangerAction.SESSIONS -> sessionCount()
}

suspend fun DataMaintenancePort.clear(action: DangerAction): Int = when (action) {
    DangerAction.ANNOTATIONS -> clearAnnotations()
    DangerAction.SESSIONS -> clearSessions()
}
