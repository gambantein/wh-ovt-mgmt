package io.github.gambantein.whovtmgmt.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import io.github.gambantein.whovtmgmt.data.book.BookLookup
import io.github.gambantein.whovtmgmt.data.book.BookLookupResult
import io.github.gambantein.whovtmgmt.data.book.CoverDownloader
import javax.inject.Singleton

/** テスト用の書籍DB。通信はせず、[results] に入れた答えを返す（なければ「見つからない」） */
class FakeBookLookup : BookLookup {
    val results = mutableMapOf<String, BookLookupResult>()
    val requested = mutableListOf<String>()

    override suspend fun lookup(isbn13: String): BookLookupResult {
        requested += isbn13
        return results[isbn13] ?: BookLookupResult.NotFound
    }
}

/** テスト用の表紙の画像。[images] に入れた URL だけ返す */
class FakeCoverDownloader : CoverDownloader {
    val images = mutableMapOf<String, ByteArray>()
    val requested = mutableListOf<String>()

    override suspend fun download(url: String): ByteArray? {
        requested += url
        return images[url]
    }
}

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [BookModule::class])
object FakeBookModule {
    @Provides
    @Singleton
    fun provideFake(): FakeBookLookup = FakeBookLookup()

    @Provides
    fun provideBookLookup(fake: FakeBookLookup): BookLookup = fake

    @Provides
    @Singleton
    fun provideFakeCovers(): FakeCoverDownloader = FakeCoverDownloader()

    @Provides
    fun provideCoverDownloader(fake: FakeCoverDownloader): CoverDownloader = fake
}
