package ar.edu.itba.harmos.testutil

import org.mockito.ArgumentCaptor
import org.mockito.Mockito

@Suppress("UNCHECKED_CAST")
fun <T> uninitialized(): T = null as T

fun <T> mAny(type: Class<T>): T = Mockito.any(type) ?: uninitialized()

inline fun <reified T : Any> mAny(): T = mAny(T::class.java)

fun <T> mEq(value: T): T = Mockito.eq(value) ?: value

fun <T> ArgumentCaptor<T>.captureK(): T = this.capture() ?: uninitialized()

inline fun <reified T : Any> captor(): ArgumentCaptor<T> = ArgumentCaptor.forClass(T::class.java)

@Suppress("UNCHECKED_CAST")
fun <T> listCaptor(): ArgumentCaptor<List<T>> = ArgumentCaptor.forClass(List::class.java) as ArgumentCaptor<List<T>>
