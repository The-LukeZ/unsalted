package com.thelukez.lzmusic.di

import javax.inject.Qualifier

/** App-lifetime scope for work that must outlive any screen (library sync). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class ApplicationScope

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher
