package com.example

import android.app.Application
import com.example.data.APKJetDatabase
import com.example.data.APKJetRepository
import com.example.data.PreferencesStore
import com.example.data.SecureCredentialStore
import com.example.github.GitHubApiClient

class APKJetApplication : Application() {
    lateinit var database: APKJetDatabase
        private set
    lateinit var repository: APKJetRepository
        private set
    lateinit var preferencesStore: PreferencesStore
        private set
    lateinit var credentialStore: SecureCredentialStore
        private set
    lateinit var gitHubClient: GitHubApiClient
        private set

    override fun onCreate() {
        super.onCreate()
        database = APKJetDatabase.getInstance(this)
        repository = APKJetRepository(this, database)
        preferencesStore = PreferencesStore(this)
        credentialStore = SecureCredentialStore(this)
        gitHubClient = GitHubApiClient { credentialStore.getGithubToken() }
    }
}
