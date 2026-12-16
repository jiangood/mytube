package com.jiangood.mytube.ai

const val OPENCODE_GO_CHAT_ENDPOINT =
    "https://opencode.ai/inference/go/openai/v1/chat/completions"

const val OPENCODE_GO_MODELS_ENDPOINT =
    "https://opencode.ai/inference/go/v1/models"

const val DEFAULT_OPENCODE_GO_MODEL = "deepseek-v4.1-flash"

data class OpenCodeModel(
    val id: String,
    val name: String,
) {
    val displayName: String get() = name.ifBlank { id }
}

enum class SummaryFailure {
    NOT_CONFIGURED,
    UNAUTHORIZED,
    FORBIDDEN,
    RATE_LIMITED,
    NETWORK,
    SERVICE,
    EMPTY,
    NO_TRANSCRIPT,
    UNKNOWN,
}

enum class SummaryStage {
    FETCHING_TRANSCRIPT,
    GENERATING,
    STREAMING,
}

class SummaryException(
    val failure: SummaryFailure,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
