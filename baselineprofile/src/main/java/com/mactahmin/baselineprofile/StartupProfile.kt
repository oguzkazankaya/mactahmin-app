package com.mactahmin.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Açılış profili: uygulama açılır, maç listesi kaydırılır, bir maç açılıp geri dönülür.
 * Bu sırada çalışan kod profile girer (kullanıcıların en sık izlediği yol).
 */
@RunWith(AndroidJUnit4::class)
class StartupProfile {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun startup() = rule.collect(packageName = "com.mactahmin.yeni", includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        // ilk açılışta veriler indirilir ve motor kurulur
        device.wait(Until.hasObject(By.scrollable(true)), 60_000)
        val list = device.findObject(By.scrollable(true))
        if (list != null) {
            list.setGestureMargin(device.displayWidth / 5)
            repeat(2) { list.fling(Direction.DOWN); device.waitForIdle() }
            list.fling(Direction.UP)
            device.waitForIdle()
        }
        // ekranın üst-orta bölümündeki maça dokunulur, maç sayfası açılır, geri dönülür
        device.click(device.displayWidth / 2, device.displayHeight * 2 / 5)
        device.waitForIdle()
        Thread.sleep(4_000)
        device.pressBack()
        device.waitForIdle()
    }
}
