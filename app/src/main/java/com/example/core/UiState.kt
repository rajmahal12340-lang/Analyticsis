package com.example.core

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiResultState {
    data object Idle : AiResultState
    data object Loading : AiResultState
    data class Streaming(val text: String) : AiResultState
    data class Success(val text: String, val modelUsed: String) : AiResultState
    data class Error(val message: String) : AiResultState
}
