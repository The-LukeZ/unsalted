package com.thelukez.unsalted.di

import javax.inject.Qualifier

/** App-lifetime scope for work that must outlive any screen (library sync). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

/** For CPU-bound work such as sorting a large list. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class DefaultDispatcher
