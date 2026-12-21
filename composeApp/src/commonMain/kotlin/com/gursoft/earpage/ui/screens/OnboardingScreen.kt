package com.gursoft.earpage.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gursoft.earpage.AppGraph
import com.gursoft.earpage.Screen
import com.gursoft.earpage.i18n.S
import com.gursoft.earpage.resources.Res
import com.gursoft.earpage.resources.logo
import com.gursoft.earpage.ui.C
import com.gursoft.earpage.ui.Type
import com.gursoft.earpage.ui.components.BigButton
import com.gursoft.earpage.ui.components.OutlineButton
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

@Composable
fun OnboardingScreen() {
    val state = AppGraph.state
    val s = S
    val pager = rememberPagerState { s.introTitles.size }
    val scope = rememberCoroutineScope()

    Column(Modifier.fillMaxSize().background(C.paper).safeDrawingPadding().padding(horizontal = 28.dp, vertical = 16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            Text(
                s.skip, style = Type.bodyStrong, color = C.muted,
                modifier = Modifier.heightIn(min = 44.dp).clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { state.finishOnboarding(Screen.Library) }
                    .padding(horizontal = 6.dp, vertical = 12.dp),
            )
        }

        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Image(
                painterResource(Res.drawable.logo),
                contentDescription = "EarPage",
                modifier = Modifier.widthIn(max = 260.dp).fillMaxWidth(0.72f).aspectRatio(1f)
                    .shadow(24.dp, RoundedCornerShape(22)),
            )
        }

        HorizontalPager(pager, Modifier.fillMaxWidth().height(176.dp)) { i ->
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(s.introTitles[i], style = Type.display.copy(fontSize = 30.sp, lineHeight = 36.sp), color = C.ink)
                Text(s.introTexts[i], style = Type.body.copy(fontSize = 16.sp, lineHeight = 22.sp), color = C.muted)
            }
        }

        Row(Modifier.padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(s.introTitles.size) { i ->
                val on = pager.currentPage == i
                Box(
                    Modifier.height(6.dp).width(if (on) 24.dp else 6.dp).clip(RoundedCornerShape(3.dp))
                        .background(if (on) C.read else C.line)
                        .clickable { scope.launch { pager.animateScrollToPage(i) } }
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BigButton(s.addFirstPdf, { state.finishOnboarding(Screen.Import) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.UploadFile)
            OutlineButton(s.browseLibrary, { state.finishOnboarding(Screen.Library) }, Modifier.fillMaxWidth())
        }
    }
}
