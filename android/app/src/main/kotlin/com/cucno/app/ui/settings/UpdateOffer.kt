package com.cucno.app.ui.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.cucno.app.Updater.Step
import com.cucno.app.ui.CucNoViewModel
import com.cucno.app.ui.components.Buddy
import com.cucno.app.ui.components.Offer
import com.cucno.app.ui.components.TextButton
import kotlinx.coroutines.delay

/** A newer version of the app: one tap fetches it and opens the phone's installer. The lump is as big as what has arrived. */
@Composable
fun UpdateOffer(vm: CucNoViewModel, canWait: Boolean) {
    val new = vm.updater.found ?: return
    val step = vm.updater.step
    val life = LocalLifecycleOwner.current
    LaunchedEffect(life) { life.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { vm.followUpdate(); delay(1_000) } } }
    Column {
        when (step) {
            Step.Found -> Offer("Có bản ${new.name}", "Nặng ${new.bytes / 1_000_000} MB", "Cập nhật", vm::update) { Buddy(LOOK, 50.dp) }
            is Step.Loading -> Offer(if (step.waiting) "Đợi xíu…" else "Đang tải ${(step.part * 100).toInt()}%", if (step.waiting) "Có mạng là tải tiếp" else "Cứ làm việc khác đi", null, {}) {
                Box(Modifier.size(50.dp), contentAlignment = Alignment.BottomCenter) { Buddy(LOOK, (16 + 34 * step.part).dp) }
            }
            Step.Ready -> Offer("Tải xong bản ${new.name}", "Sổ vẫn còn nguyên", "Cài", vm::update) { Buddy(LOOK, 50.dp) }
        }
        if (canWait && step !is Step.Loading) TextButton(onClick = vm.updater::later, modifier = Modifier.align(Alignment.End)) { Text("Để sau") }
    }
}

private const val LOOK = 6
