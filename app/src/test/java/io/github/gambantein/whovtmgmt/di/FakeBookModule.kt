package io.github.gambantein.whovtmgmt.di

import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import io.github.gambantein.whovtmgmt.data.book.BookLookup
import io.github.gambantein.whovtmgmt.data.book.BookLookupResult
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

@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [BookModule::class])
object FakeBookModule {
    @Provides
    @Singleton
    fun provideFake(): FakeBookLookup = FakeBookLookup()

    @Provides
    fun provideBookLookup(fake: FakeBookLookup): BookLookup = fake
}
