package net.winedownwednesday.web.di

import net.winedownwednesday.web.data.network.KtorClientInstance
import net.winedownwednesday.web.data.network.RemoteDataSource
import net.winedownwednesday.web.data.repositories.AppRepository
import net.winedownwednesday.web.viewmodels.AboutPageViewModel
import net.winedownwednesday.web.viewmodels.AuthPageViewModel
import net.winedownwednesday.web.viewmodels.BlogPageViewModel
import net.winedownwednesday.web.viewmodels.EventsPageViewModel
import net.winedownwednesday.web.viewmodels.HomePageViewModel
import net.winedownwednesday.web.viewmodels.MembersPageViewModel
import net.winedownwednesday.web.viewmodels.PodcastsPageViewModel
import net.winedownwednesday.web.viewmodels.WinePageViewModel
import net.winedownwednesday.web.viewmodels.MessagingViewModel
import org.koin.dsl.module

/**
 * Tracks non-Home singleton ViewModels that have actually been instantiated so
 * [AppNavigation] can run deterministic logout / sessionEpoch cleanup without
 * eagerly constructing all 6 secondary ViewModels on Frame 1 of `#home`.
 */
class LazyViewModelTracker {
    var members: MembersPageViewModel? = null
    var events: EventsPageViewModel? = null
    var podcasts: PodcastsPageViewModel? = null
    var wine: WinePageViewModel? = null
    var blog: BlogPageViewModel? = null
    var messaging: MessagingViewModel? = null
}

val provideLazyViewModelTracker = module {
    single { LazyViewModelTracker() }
}

val provideHttpClient = module {
    single {
        KtorClientInstance.httpClient
    }
}

val provideApiService = module{
    single { RemoteDataSource(get())}
}

val provideAppRepository = module {
    single {
        AppRepository(get())
    }
}

val provideMembersViewModel = module {
    single {
        MembersPageViewModel(get()).also {
            get<LazyViewModelTracker>().members = it
        }
    }
}

val provideEventsPageViewModel = module {
    single {
        EventsPageViewModel(get()).also {
            get<LazyViewModelTracker>().events = it
        }
    }
}

val providePodcastsPageViewModel = module {
    single {
        PodcastsPageViewModel(get()).also {
            get<LazyViewModelTracker>().podcasts = it
        }
    }
}

val provideAboutPageViewModel = module {
    single { AboutPageViewModel(get()) }
}

val provideWinePageViewModel = module {
    single {
        WinePageViewModel(get()).also {
            get<LazyViewModelTracker>().wine = it
        }
    }
}

val provideAuthPageViewModel = module {
    single { AuthPageViewModel(get()) }
}

val provideHomePageViewModel = module {
    single { HomePageViewModel(get()) }
}

val provideBlogPageViewModel = module {
    single {
        BlogPageViewModel(get()).also {
            get<LazyViewModelTracker>().blog = it
        }
    }
}

val provideMessagingViewModel = module {
    single {
        MessagingViewModel(get(), get()).also {
            get<LazyViewModelTracker>().messaging = it
        }
    }
}

val appModule  =
    listOf(
        provideLazyViewModelTracker,
        provideHttpClient,
        provideApiService,
        provideAppRepository,
        provideMembersViewModel,
        provideEventsPageViewModel,
        providePodcastsPageViewModel,
        provideAboutPageViewModel,
        provideWinePageViewModel,
        provideAuthPageViewModel,
        provideHomePageViewModel,
        provideBlogPageViewModel,
        provideMessagingViewModel,
    )
