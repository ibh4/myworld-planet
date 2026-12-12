package com.myworld.planet

import android.app.Application
import com.myworld.planet.data.MyWorldDb

class MyWorldApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // 提前打开数据库会触发建表；失败时由各页面显示可读错误，而不是让进程崩溃。
        runCatching { MyWorldDb.get(this).writableDatabase }
    }
}
