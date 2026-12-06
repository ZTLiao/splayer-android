package com.splayer.android

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.splayer.android.di.AppContainer
import com.splayer.android.util.CrashReporter
import com.splayer.android.util.DohDns
import okhttp3.OkHttpClient

class SPlayerApplication : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        // 必须在最早期安装，保证容器初始化等启动阶段异常也能被捕获。
            CrashReporter.install(this)
            super.onCreate()
            container = AppContainer(this)
            com.splayer.android.util.CacheCleanupWorker.schedule(this)
    }

    /** Coil 图片加载也走 DoH，解决真机封面域名 DNS 解析失败。 */
    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient {
                OkHttpClient.Builder()
                    .dns(DohDns.shared)
                    .build()
            }
            .build()
    }
}
