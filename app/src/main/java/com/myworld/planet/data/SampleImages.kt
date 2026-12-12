package com.myworld.planet.data

import android.content.Context
import java.io.File
import java.io.FileOutputStream

/**
 * 示例图片：随安装包内置的真实照片（assets/sample_photos），首次使用时复制到应用私有目录。
 * 不再使用程序绘制的占位图；示例记录在界面上仍带“示例”标记。
 */
object SampleImages {

    data class Paths(val fullPath: String, val thumbPath: String)

    /** 供记录页“示例图片”使用：点一下即可载入，交给端侧视觉模型真实识别。 */
    data class Case(val key: String, val label: String, val saved: Paths)

    private val bundled = listOf(
        "coffee" to "coffee",
        "shanghai" to "bund",
        "hangzhou" to "restaurant",
        "competition" to "exhibition",
        "chengdu" to "hotpot",
    )

    fun cases(context: Context): List<Case> {
        val all = ensure(context)
        return listOf(
            "coffee" to "咖啡机订单",
            "shanghai" to "上海夜景",
            "competition" to "比赛海报",
        ).mapNotNull { (key, label) ->
            all[key]?.let { Case(key, label, it) }
        }
    }

    fun ensure(context: Context): Map<String, Paths> {
        val dir = File(context.filesDir, "images").apply { mkdirs() }
        return bundled.mapNotNull { (key, file) ->
            val full = copyAsset(context, "sample_photos/$file.jpg", File(dir, "photo_$key.jpg"))
            val thumb = copyAsset(context, "sample_photos/$file-thumb.jpg", File(dir, "photo_${key}_thumb.jpg"))
            if (full != null && thumb != null) key to Paths(full.absolutePath, thumb.absolutePath) else null
        }.toMap()
    }

    private fun copyAsset(context: Context, assetPath: String, target: File): File? = runCatching {
        if (target.exists() && target.length() > 0) return@runCatching target
        context.assets.open(assetPath).use { input ->
            FileOutputStream(target).use { output -> input.copyTo(output) }
        }
        target
    }.getOrNull()
}
