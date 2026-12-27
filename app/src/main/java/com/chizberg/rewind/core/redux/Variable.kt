package com.chizberg.rewind.core.redux

class Variable<T>(
    private val getter: () -> T,
) {
    val value: T get() = getter()

    fun <U> map(transform: (T) -> U): Variable<U> = Variable { transform(getter()) }
}
