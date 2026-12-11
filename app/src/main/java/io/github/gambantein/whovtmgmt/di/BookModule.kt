package io.github.gambantein.whovtmgmt.di

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.gambantein.whovtmgmt.data.book.BookLookup
import io.github.gambantein.whovtmgmt.data.book.CoverDownloader
import io.github.gambantein.whovtmgmt.data.book.UrlCoverDownloader
import io.github.gambantein.whovtmgmt.data.book.OnlineBookLookup

/** 書籍DB（設計書 3.13）。テストでは FakeBookModule に差し替える */
@Module
@InstallIn(SingletonComponent::class)
abstract class BookModule {
    @Binds
    abstract fun bindBookLookup(impl: OnlineBookLookup): BookLookup

    @Binds
    abstract fun bindCoverDownloader(impl: UrlCoverDownloader): CoverDownloader
}
