
package com.lings.venera.ui.pages

import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.swing.Swing
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReplyThreadAnimationTest {
    @Test
    fun followingCommentTracksReplyHeightOnEveryFrame() =
        runBlocking {
            withContext(Dispatchers.Swing) {
                var expanded by mutableStateOf(true)
                var rootBounds = Rect.Zero
                var followingBounds = Rect.Zero
                var repliesComposed = false
                val scene =
                    ImageComposeScene(400, 900, coroutineContext = Dispatchers.Swing) {
                        // The app's shared transitions put comments inside a lookahead scope.
                        SharedTransitionLayout {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                item(key = "root") {
                                    Column(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .animateItem(placementSpec = null)
                                                .onGloballyPositioned { rootBounds = it.boundsInRoot() }
                                                .background(Color.LightGray)
                                                .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(Modifier.fillMaxWidth().height(160.dp))
                                        Column {
                                            Box(Modifier.fillMaxWidth().height(40.dp))
                                            ReplyThreadVisibility(expanded) {
                                                DisposableEffect(Unit) {
                                                    repliesComposed = true
                                                    onDispose { repliesComposed = false }
                                                }
                                                Box(Modifier.fillMaxWidth().height(240.dp).background(Color.Blue))
                                            }
                                        }
                                    }
                                }
                                item(key = "following") {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .animateItem(placementSpec = null)
                                            .onGloballyPositioned { followingBounds = it.boundsInRoot() }
                                            .background(Color.Red),
                                    )
                                }
                            }
                        }
                    }
                var time = 0L

                suspend fun frame() {
                    Snapshot.sendApplyNotifications()
                    time += 16_666_667L
                    scene.render(time).close()
                    yield()
                }
                try {
                    repeat(10) { frame() }
                    val changes =
                        listOf(
                            false to 25,
                            true to 4,
                            false to 25,
                            true to 25,
                            false to 4,
                            true to 4,
                            false to 25,
                            true to 25,
                        )
                    for ((target, frameCount) in changes) {
                        expanded = target
                        val heights = mutableListOf<Float>()
                        repeat(frameCount) { index ->
                            frame()
                            heights += rootBounds.height
                            assertTrue(
                                abs(followingBounds.top - rootBounds.bottom - 10F) <= 1F,
                                "expanded=$target frame=$index: next=${followingBounds.top}, rootBottom=${rootBounds.bottom}",
                            )
                        }
                        if (frameCount == 25) {
                            assertTrue(heights.distinct().size > 3, "Reply height should animate, not jump: $heights")
                            assertEquals(if (target) 480F else 232F, rootBounds.height)
                            assertEquals(
                                target,
                                repliesComposed,
                                "Replies should be disposed only after the exit finishes",
                            )
                        }
                    }
                } finally {
                    scene.close()
                }
            }
        }
}
