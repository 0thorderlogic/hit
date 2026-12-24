package com.local.habitgrid.ui

import android.content.Context
import android.provider.Settings.Global
import android.view.View
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.HoverInteraction
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.CompositionContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.lifecycle.Lifecycle
import com.local.habitgrid.data.Repo
import kotlinx.coroutines.launch

/**
 * The one switch behind every animation in the app. Compose multiplies all animation times by this,
 * so zero means each one jumps straight to its end. Follows the phone's own setting too.
 */
private class Motion(private val c: Context) : MotionDurationScale {
    override val scaleFactor: Float
        get() = if (Repo.state.value.settings.animations) Global.getFloat(c.contentResolver, Global.ANIMATOR_DURATION_SCALE, 1f) else 0f
}

@OptIn(ExperimentalComposeUiApi::class)
fun View.motionAwareComposer(lifecycle: Lifecycle): CompositionContext =
    createLifecycleAwareWindowRecomposer(Motion(context.applicationContext), lifecycle)

/** Touch, hover and focus feedback with no movement, in place of ripples while animations are off. */
val StillIndication: IndicationNodeFactory = Still(0.18f)

/** For the view switcher: its moving highlight already answers a tap, so only focus and hover show. */
val QuietIndication: IndicationNodeFactory = Still(0f)

private class Still(private val pressed: Float) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Highlight(interactionSource, pressed)
    override fun hashCode() = pressed.hashCode()
    override fun equals(other: Any?) = other === this

    private class Highlight(private val source: InteractionSource, private val pressed: Float) : Modifier.Node(), DrawModifierNode {
        private var alpha by mutableFloatStateOf(0f)

        override fun onAttach() {
            coroutineScope.launch {
                val active = mutableListOf<Interaction>()
                source.interactions.collect { i ->
                    when (i) {
                        is PressInteraction.Press, is FocusInteraction.Focus, is HoverInteraction.Enter -> active += i
                        is PressInteraction.Release -> active -= i.press
                        is PressInteraction.Cancel -> active -= i.press
                        is FocusInteraction.Unfocus -> active -= i.focus
                        is HoverInteraction.Exit -> active -= i.enter
                    }
                    alpha = when { active.any { it is PressInteraction.Press } -> pressed; active.any { it is FocusInteraction.Focus } -> 0.14f; active.isNotEmpty() -> 0.08f; else -> 0f }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            drawContent()
            if (alpha > 0f) drawRect(Color.Gray, alpha = alpha)
        }
    }
}
