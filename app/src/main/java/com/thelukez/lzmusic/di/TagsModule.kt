package com.thelukez.lzmusic.di

import com.thelukez.lzmusic.data.tags.JAudioTaggerEngine
import com.thelukez.lzmusic.data.tags.TagEngine
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class TagsModule {
    @Binds
    abstract fun bindTagEngine(impl: JAudioTaggerEngine): TagEngine
}
