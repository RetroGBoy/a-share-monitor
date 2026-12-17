package com.workbuddy.ashare.monitor.di

import android.content.Context
import com.workbuddy.ashare.monitor.core.data.StaticRepo
import com.workbuddy.ashare.monitor.core.storage.AppPrefs
import com.workbuddy.ashare.monitor.data.repository.MarketRepository
import com.workbuddy.ashare.monitor.data.repository.HoldingRepository
import com.workbuddy.ashare.monitor.data.repository.FeedRepository
import com.workbuddy.ashare.monitor.domain.usecase.GetStrategyUseCase
import com.workbuddy.ashare.monitor.domain.usecase.GetPortfolioStrategyUseCase
import com.workbuddy.ashare.monitor.ota.OtaManager
import com.workbuddy.ashare.monitor.ota.OtaPushManager

/** 轻量依赖容器（架构骨架阶段）：集中构造，避免散落 new。 */
object ServiceLocator {
    @Volatile private var appContext: Context? = null
    private var prefs: AppPrefs? = null
    private var marketRepo: MarketRepository? = null
    private var holdingRepo: HoldingRepository? = null
    private var feedRepo: FeedRepository? = null
    private var strategyUseCase: GetStrategyUseCase? = null
    private var portfolioStrategyUseCase: GetPortfolioStrategyUseCase? = null
    private var otaManager: OtaManager? = null
    private var otaPushManager: OtaPushManager? = null

    fun init(context: Context) {
        appContext = context.applicationContext
        StaticRepo.init(appContext!!)
    }

    private fun ctx(): Context = appContext ?: throw IllegalStateException("ServiceLocator 未初始化")

    /** 供需要 Context 的通知/推送组件使用（返回 applicationContext，不持有 Activity）。 */
    fun applicationContext(): Context = ctx()

    fun prefs(): AppPrefs = prefs ?: synchronized(this) {
        AppPrefs(ctx()).also { prefs = it }
    }

    fun marketRepository(): MarketRepository = marketRepo ?: synchronized(this) {
        MarketRepository(prefs()).also { marketRepo = it }
    }

    fun holdingRepository(): HoldingRepository = holdingRepo ?: synchronized(this) {
        HoldingRepository(prefs()).also { holdingRepo = it }
    }

    fun feedRepository(): FeedRepository = feedRepo ?: synchronized(this) {
        FeedRepository().also { feedRepo = it }
    }

    fun strategyUseCase(): GetStrategyUseCase = strategyUseCase ?: synchronized(this) {
        GetStrategyUseCase(prefs()).also { strategyUseCase = it }
    }

    fun portfolioStrategyUseCase(): GetPortfolioStrategyUseCase = portfolioStrategyUseCase ?: synchronized(this) {
        GetPortfolioStrategyUseCase().also { portfolioStrategyUseCase = it }
    }

    fun otaManager(): OtaManager = otaManager ?: synchronized(this) {
        OtaManager(ctx(), prefs()).also { otaManager = it }
    }

    fun otaPushManager(): OtaPushManager = otaPushManager ?: synchronized(this) {
        OtaPushManager(ctx(), prefs()).also { otaPushManager = it }
    }
}
