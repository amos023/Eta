package io.github.mangi.eta.data.model

import kotlinx.serialization.Serializable

/**
 * 主/支线双线模式配置。
 *
 * - [mainModelId]：主线用于陪聊与定方案；null 表示跟随当前会话模型。
 * - [branchModelId]：支线用于执行任务；null 表示跟随当前会话模型。
 * - [branchRetentionHours]：支线会话在完成后的保留时长，超时自动清理。
 */
@Serializable
internal data class DualLaneSettings(
    val mainModelId: String? = null,
    val branchModelId: String? = null,
    val branchRetentionHours: Int = 24,
) {
    val resolvedMainModelId: String? get() = mainModelId?.takeIf { it.isNotBlank() }
    val resolvedBranchModelId: String? get() = branchModelId?.takeIf { it.isNotBlank() }
}
