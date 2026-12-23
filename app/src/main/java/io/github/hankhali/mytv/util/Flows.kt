package io.github.hankhali.mytv.util

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/** Emits null first, so screens can tell "not loaded yet" from "loaded and empty". */
fun <T : Any> Flow<T>.startWithNull(): Flow<T?> = map<T, T?> { it }.onStart { emit(null) }
