package com.CutePZY.SkyADB.model

import kotlinx.coroutines.CancellationException

/** 协程取消属于生命周期控制，不应被当作操作失败处理。 */
inline fun <T> operationCatching(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (error: CancellationException) {
        throw error
    } catch (error: Exception) {
        Result.failure(error)
    }
