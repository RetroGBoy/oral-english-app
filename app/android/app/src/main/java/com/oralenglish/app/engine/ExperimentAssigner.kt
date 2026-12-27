package com.oralenglish.app.engine

import java.security.MessageDigest

/**
 * Local-only assignment for the seven experiments in docs/15_AB_EXPERIMENT.md.
 *
 *  * The variant follows from a hash of the on-device random id and the experiment id, so it is
 *    stable for a learner across restarts and never needs to be stored or transmitted.
 *  * Group A is always the shipped default experience. A learner who opts out, and any learner in
 *    a minor mode for the two experiments that touch the praise layer, gets A.
 *  * Nothing here reads or writes the network, the device id, or any personal attribute.
 */
object ExperimentAssigner {
    const val OPT_IN_ALL = "all"
    val EXPERIMENTS: List<String> = (1..7).map { "AB-%02d".format(it) }

    /** Short names used in the settings screen. */
    val TITLES: Map<String, String> = mapOf(
        "AB-01" to "释义：点选才显示 / 默认双语",
        "AB-02" to "练习顺序：同主题连练 / 跨主题交错",
        "AB-03" to "反馈时机：每轮即时 / 本轮结束汇总",
        "AB-04" to "提示方式：逐级递进 / 一次给全",
        "AB-05" to "反馈强度：克制 / 鲜明",
        "AB-06" to "附带效果层：开启 / 全程关闭",
        "AB-07" to "复习间隔：标准 / 更短"
    )

    /** Experiments a learner in a minor mode never enters (they vary the praise layer). */
    val MINOR_EXCLUDED: Set<String> = setOf("AB-05", "AB-06")

    fun assign(experimentId: String, localUserId: String, optedOut: Boolean = false, minorMode: Boolean = false): String {
        if (optedOut || (minorMode && experimentId in MINOR_EXCLUDED)) return "A"
        return if (bucket(experimentId, localUserId) < 50) "A" else "B"
    }

    fun assignAll(localUserId: String, optedOut: Boolean = false, minorMode: Boolean = false): Map<String, String> =
        EXPERIMENTS.associateWith { assign(it, localUserId, optedOut, minorMode) }

    /** 0..99, uniform for ids that are already random. */
    fun bucket(experimentId: String, localUserId: String): Int {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$localUserId|$experimentId".toByteArray(Charsets.UTF_8))
        val v = ((digest[0].toInt() and 0xFF) shl 24) or ((digest[1].toInt() and 0xFF) shl 16) or
            ((digest[2].toInt() and 0xFF) shl 8) or (digest[3].toInt() and 0xFF)
        return (v and 0x7FFFFFFF) % 100
    }

    /**
     * Turns raw event figures into the numbers an experiment is judged by.
     *
     * A rate always carries its own denominator; with a zero denominator it is null so the screen
     * can say "暂无数据" instead of showing a misleading 0% or 100%. A mean is the average of the
     * numeric value stored with that event (a band 0..4, or seconds).
     */
    data class Metric(val label: String, val numerator: Int = 0, val denominator: Int = 0, val mean: Double? = null) {
        val rate: Double? get() = if (mean != null || denominator == 0) null else numerator.toDouble() / denominator
    }

    data class Arm(val variant: String, val completes: Int, val metrics: List<Metric>)

    /** Count of events of one type, and the sum of their numeric values. */
    data class Figures(val count: Int = 0, val valueSum: Double = 0.0)

    fun summarize(experimentId: String, figures: (variant: String, type: String) -> Figures): List<Arm> {
        fun cnt(v: String, t: String) = figures(v, t).count
        fun mean(v: String, t: String): Double? = figures(v, t).let { if (it.count == 0) null else it.valueSum / it.count }
        fun rate(label: String, v: String, num: String, den: String) = Metric(label, cnt(v, num), cnt(v, den))
        fun perSession(label: String, v: String, t: String) = Metric(label, cnt(v, t), cnt(v, "session_complete"))
        fun average(label: String, v: String, t: String) = Metric(label, cnt(v, t), cnt(v, t), mean(v, t))
        return listOf("A", "B").map { v ->
            val done = cnt(v, "session_complete")
            val metrics = when (experimentId) {
                "AB-01" -> listOf(rate("释义点选率", v, "gloss_click", "card_view"), rate("练习完成率", v, "session_complete", "session_start"))
                "AB-02" -> listOf(average("首次尝试平均分档", v, "first_attempt"), average("每次练习平均用时（秒）", v, "session_complete"),
                    rate("挫败退出率", v, "frustration_exit", "session_start"))
                "AB-03" -> listOf(rate("修复重试率", v, "repair_retry", "session_complete"), average("首次尝试平均分档", v, "first_attempt"))
                "AB-04" -> listOf(perSession("每次练习求助次数", v, "help"), average("首次尝试平均分档", v, "first_attempt"))
                "AB-05" -> listOf(perSession("每次练习后自愿加练", v, "voluntary_extra"), Metric("T3 越界次数", cnt(v, "t3_overflow")))
                "AB-06" -> listOf(rate("练习完成率", v, "session_complete", "session_start"), perSession("每次练习后自愿加练", v, "voluntary_extra"))
                "AB-07" -> listOf(Metric("每个活跃日的练习次数", cnt(v, "session_complete"), cnt(v, "active_day")),
                    rate("14 天后仍保持（分档 ≥3）", v, "retention14_kept", "retention14_total"))
                else -> emptyList()
            }
            Arm(v, done, metrics)
        }
    }
}
