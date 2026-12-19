package net.winedownwednesday.web.composables

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.draw.paint
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.MeshGradientPainter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.blur.BlurRadiusSpec
import androidx.compose.ui.graphics.blur.BlurStop
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onVisibilityChanged
import androidx.compose.ui.platform.webgl.rememberWebGLRenderTarget
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import org.khronos.webgl.WebGLRenderingContext

@JsFun(
    """() => {
    try {
        return Boolean(
            typeof window !== 'undefined' &&
            window.matchMedia &&
            window.matchMedia('(prefers-reduced-motion: reduce)').matches
        );
    } catch (_) {
        return false;
    }
}"""
)
private external fun jsPrefersReducedMotion(): Boolean

/**
 * Returns `true` when the browser reports `prefers-reduced-motion: reduce`.
 */
fun isReducedMotionPreferred(): Boolean = jsPrefersReducedMotion()

/**
 * Provides the root [SharedTransitionScope] from [AppNavigation] so list/grid
 * cards can morph cleanly into detail views.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/**
 * Reduced-motion-safe [SharedTransitionScope.sharedElement] helper for mutually
 * exclusive views inside `AnimatedContent` / `AnimatedVisibility`.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.wdwSharedElement(
    key: Any,
    animatedVisibilityScope: AnimatedVisibilityScope?,
): Modifier {
    val scope = LocalSharedTransitionScope.current ?: return this
    if (animatedVisibilityScope == null || jsPrefersReducedMotion()) return this
    return with(scope) {
        this@wdwSharedElement.sharedElement(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = animatedVisibilityScope,
        )
    }
}

/**
 * Reduced-motion-safe [SharedTransitionScope.sharedBounds] helper for text/title
 * morphs inside `AnimatedContent`.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.wdwSharedBounds(
    key: Any,
    animatedVisibilityScope: AnimatedVisibilityScope?,
): Modifier {
    val scope = LocalSharedTransitionScope.current ?: return this
    if (animatedVisibilityScope == null || jsPrefersReducedMotion()) return this
    return with(scope) {
        this@wdwSharedBounds.sharedBounds(
            sharedContentState = rememberSharedContentState(key = key),
            animatedVisibilityScope = animatedVisibilityScope,
        )
    }
}

/**
 * Reduced-motion-safe [SharedTransitionScope.sharedElementWithCallerManagedVisibility]
 * helper for in-window detail overlays where the underlying list remains mounted.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.wdwSharedElementManaged(
    key: Any,
    visible: Boolean,
): Modifier {
    val scope = LocalSharedTransitionScope.current ?: return this
    if (jsPrefersReducedMotion()) return this
    return with(scope) {
        this@wdwSharedElementManaged.sharedElementWithCallerManagedVisibility(
            sharedContentState = rememberSharedContentState(key = key),
            visible = visible,
        )
    }
}

@JsFun(
    """(gl, vertexSrc, fragmentSrc) => {
    try {
        const compile = (type, src) => {
            const sh = gl.createShader(type);
            if (!sh) return null;
            gl.shaderSource(sh, src);
            gl.compileShader(sh);
            if (!gl.getShaderParameter(sh, gl.COMPILE_STATUS)) {
                gl.deleteShader(sh);
                return null;
            }
            return sh;
        };
        const vs = compile(gl.VERTEX_SHADER, vertexSrc);
        const fs = compile(gl.FRAGMENT_SHADER, fragmentSrc);
        if (!vs || !fs) return null;
        const prog = gl.createProgram();
        if (!prog) return null;
        gl.attachShader(prog, vs);
        gl.attachShader(prog, fs);
        gl.linkProgram(prog);
        gl.deleteShader(vs);
        gl.deleteShader(fs);
        if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) {
            gl.deleteProgram(prog);
            return null;
        }
        const buf = gl.createBuffer();
        gl.bindBuffer(gl.ARRAY_BUFFER, buf);
        gl.bufferData(
            gl.ARRAY_BUFFER,
            new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]),
            gl.STATIC_DRAW
        );
        return {
            program: prog,
            buffer: buf,
            posLoc: gl.getAttribLocation(prog, 'a_pos'),
            timeLoc: gl.getUniformLocation(prog, 'u_time'),
            resLoc: gl.getUniformLocation(prog, 'u_res'),
            darkLoc: gl.getUniformLocation(prog, 'u_dark'),
        };
    } catch (_) {
        return null;
    }
}"""
)
private external fun jsInitBokehProgram(
    gl: WebGLRenderingContext,
    vertexSrc: String,
    fragmentSrc: String,
): JsAny?

@JsFun(
    """(gl, handle, width, height, timeSec, isDark) => {
    if (!handle || !handle.program) return;
    gl.viewport(0, 0, width, height);
    gl.useProgram(handle.program);
    gl.bindBuffer(gl.ARRAY_BUFFER, handle.buffer);
    gl.enableVertexAttribArray(handle.posLoc);
    gl.vertexAttribPointer(handle.posLoc, 2, gl.FLOAT, false, 0, 0);
    gl.uniform1f(handle.timeLoc, timeSec);
    gl.uniform2f(handle.resLoc, width, height);
    gl.uniform1f(handle.darkLoc, isDark ? 1.0 : 0.0);
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
}"""
)
private external fun jsDrawBokehFrame(
    gl: WebGLRenderingContext,
    handle: JsAny,
    width: Int,
    height: Int,
    timeSec: Float,
    isDark: Boolean,
)

@JsFun(
    """(gl, handle) => {
    try {
        if (!handle) return;
        if (handle.buffer) gl.deleteBuffer(handle.buffer);
        if (handle.program) gl.deleteProgram(handle.program);
    } catch (_) {}
}"""
)
private external fun jsDisposeBokehProgram(gl: WebGLRenderingContext, handle: JsAny)

private const val BOKEH_VERTEX_SHADER = """
attribute vec2 a_pos;
void main() {
    gl_Position = vec4(a_pos, 0.0, 1.0);
}
"""

private const val BOKEH_FRAGMENT_SHADER = """
precision mediump float;
uniform float u_time;
uniform vec2 u_res;
uniform float u_dark;

void main() {
    vec2 uv = gl_FragCoord.xy / max(u_res, vec2(1.0));
    float aspect = u_res.x / max(u_res.y, 1.0);
    vec2 p = vec2((uv.x - 0.5) * aspect, uv.y - 0.5);

    vec2 c1 = vec2(sin(u_time * 0.28) * 0.45, cos(u_time * 0.21) * 0.20);
    vec2 c2 = vec2(cos(u_time * 0.22 + 1.8) * 0.55, sin(u_time * 0.19 + 0.7) * 0.22);
    vec2 c3 = vec2(sin(u_time * 0.16 + 3.4) * 0.35, cos(u_time * 0.25 + 2.1) * 0.18);

    float g1 = exp(-dot(p - c1, p - c1) * 4.5);
    float g2 = exp(-dot(p - c2, p - c2) * 5.2);
    float g3 = exp(-dot(p - c3, p - c3) * 6.0);

    vec3 baseDark = vec3(0.055, 0.028, 0.036);
    vec3 burgundy = vec3(0.50, 0.0, 0.14);
    vec3 orange = vec3(1.0, 0.50, 0.20);
    vec3 gold = vec3(0.83, 0.69, 0.22);

    vec3 darkCol = baseDark + burgundy * g1 * 0.62 + orange * g2 * 0.24 + gold * g3 * 0.18;

    vec3 baseLight = vec3(0.985, 0.968, 0.935);
    vec3 champagne = vec3(0.96, 0.88, 0.72);
    vec3 rose = vec3(0.95, 0.80, 0.76);
    vec3 lightCol = mix(baseLight, champagne, clamp(g1 * 0.55 + g3 * 0.35, 0.0, 1.0));
    lightCol = mix(lightCol, rose, clamp(g2 * 0.35, 0.0, 1.0));

    vec3 col = mix(lightCol, darkCol, u_dark);
    gl_FragColor = vec4(col, 1.0);
}
"""

/**
 * Material 3 Expressive morphing [LoadingIndicator] branded in WDW Orange.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WdwLoadingIndicator(
    modifier: Modifier = Modifier,
    color: Color = WdwOrange,
    size: Dp = 44.dp,
    contained: Boolean = false,
) {
    if (contained) {
        ContainedLoadingIndicator(
            modifier = modifier.size(size),
            indicatorColor = color,
        )
    } else {
        LoadingIndicator(
            modifier = modifier.size(size),
            color = color,
        )
    }
}

/**
 * Material 3 Expressive indeterminate [LinearWavyProgressIndicator] branded in
 * WDW Orange. Flattens cleanly to `amplitude = 0f` when `prefers-reduced-motion`
 * is active.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WdwLinearWavyProgress(
    modifier: Modifier = Modifier,
    color: Color = WdwOrange,
    trackColor: Color = Color.Transparent,
) {
    val reducedMotion = remember { isReducedMotionPreferred() }
    LinearWavyProgressIndicator(
        modifier = modifier,
        color = color,
        trackColor = trackColor,
        amplitude = if (reducedMotion) 0f else 1f,
    )
}

/**
 * Subtle Compose 1.13 [Modifier.innerShadow] recessed depth for dark search
 * bars and composer input wells.
 */
fun Modifier.wdwInnerShadow(
    shape: Shape,
    color: Color = Color.Black,
    radius: Dp = 6.dp,
    alpha: Float = 0.24f,
): Modifier = this.innerShadow(
    shape = shape,
    shadow = Shadow(
        radius = radius,
        color = color,
        alpha = alpha,
        offset = DpOffset(0.dp, 2.dp),
    ),
)

/**
 * Rich multi-point [MeshGradientPainter] tailored to WDW's dark burgundy/gold
 * and light warm-champagne editorial themes (Compose 1.12/1.13 graphics).
 */
@Composable
fun rememberWdwHeroMeshPainter(isDark: Boolean): MeshGradientPainter =
    remember(isDark) {
        MeshGradientPainter(
            rows = 2,
            columns = 2,
            hasBicubicColor = true,
        ) {
            if (isDark) {
                setVertex(0, 0, position = Offset(0.0f, 0.0f), color = Color(0xFF14070B))
                setVertex(0, 1, position = Offset(0.5f, 0.0f), color = Color(0xFF3E0818))
                setVertex(0, 2, position = Offset(1.0f, 0.0f), color = Color(0xFF1D0C08))

                setVertex(1, 0, position = Offset(0.0f, 0.5f), color = Color(0xFF280610))
                setVertex(1, 1, position = Offset(0.5f, 0.5f), color = Color(0xFF5A0B20))
                setVertex(1, 2, position = Offset(1.0f, 0.5f), color = Color(0xFF3A1B0E))

                setVertex(2, 0, position = Offset(0.0f, 1.0f), color = Color(0xFF0A0507))
                setVertex(2, 1, position = Offset(0.5f, 1.0f), color = Color(0xFF1B090D))
                setVertex(2, 2, position = Offset(1.0f, 1.0f), color = Color(0xFF0D0806))
            } else {
                setVertex(0, 0, position = Offset(0.0f, 0.0f), color = Color(0xFFFEFBF4))
                setVertex(0, 1, position = Offset(0.5f, 0.0f), color = Color(0xFFF6E7CA))
                setVertex(0, 2, position = Offset(1.0f, 0.0f), color = Color(0xFFF9E5D2))

                setVertex(1, 0, position = Offset(0.0f, 0.5f), color = Color(0xFFF5E6CD))
                setVertex(1, 1, position = Offset(0.5f, 0.5f), color = Color(0xFFEFD4B4))
                setVertex(1, 2, position = Offset(1.0f, 0.5f), color = Color(0xFFF7E4D8))

                setVertex(2, 0, position = Offset(0.0f, 1.0f), color = Color(0xFFFAF6EE))
                setVertex(2, 1, position = Offset(0.5f, 1.0f), color = Color(0xFFF4EBD9))
                setVertex(2, 2, position = Offset(1.0f, 1.0f), color = Color(0xFFFAF3E6))
            }
        }
    }

/**
 * Branded ambient glow shadow using Compose 1.13's [Modifier.dropShadow].
 */
fun Modifier.wdwGlowShadow(
    shape: Shape,
    color: Color = WdwOrange,
    radius: Dp = 18.dp,
    spread: Dp = 0.dp,
    alpha: Float = 0.22f,
    offset: DpOffset = DpOffset(0.dp, 6.dp),
): Modifier = this.dropShadow(
    shape = shape,
    shadow = Shadow(
        radius = radius,
        spread = spread,
        color = color.copy(alpha = alpha),
        offset = offset,
    ),
)

/**
 * Progressive bottom blur using Compose 1.13's [BlurRadiusSpec.verticalGradient]
 * so hero photography remains tack-sharp above and softly melts into bottom text overlays.
 */
fun Modifier.wdwBottomProgressiveBlur(
    maxRadius: Dp = 12.dp,
    clearUntilFraction: Float = 0.55f,
): Modifier = this.blur(
    blurRadiusSpec = BlurRadiusSpec.verticalGradient(
        stops = listOf(
            BlurStop(fraction = 0.0f, radius = 0.dp),
            BlurStop(fraction = clearUntilFraction.coerceIn(0.1f, 0.9f), radius = 0.dp),
            BlurStop(fraction = 1.0f, radius = maxRadius),
        )
    ),
    edgeTreatment = BlurredEdgeTreatment.Rectangle,
)

/**
 * Ambient hero backdrop combining Compose 1.13's [MeshGradientPainter] (instant Frame-1
 * & reduced-motion fallback) with an optional, low-GPU-cost CMP 1.13 WebGL2 bokeh shader
 * via [rememberWebGLRenderTarget]. Automatically pauses when scrolled off-screen or
 * when the browser tab is hidden.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WdwAmbientHeroBackdrop(
    isDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val meshPainter = rememberWdwHeroMeshPainter(isDark = isDark)
    val reducedMotion = remember { jsPrefersReducedMotion() }
    var isInViewport by remember { mutableStateOf(true) }

    Box(
        modifier = modifier
            .paint(meshPainter, contentScale = ContentScale.FillBounds)
            .onVisibilityChanged(minFractionVisible = 0.05f) { visible ->
                isInViewport = visible
            }
    ) {
        if (!reducedMotion) {
            AmbientWebGlBokehLayer(
                isDark = isDark,
                active = isInViewport,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
@Composable
private fun AmbientWebGlBokehLayer(
    isDark: Boolean,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    val renderTarget = rememberWebGLRenderTarget(size = DpSize(512.dp, 220.dp)) ?: return
    val gl = renderTarget.webGLContext
    val shaderHandle = remember(gl) {
        jsInitBokehProgram(gl, BOKEH_VERTEX_SHADER, BOKEH_FRAGMENT_SHADER)
    }
    var hasRenderedFrame by remember(renderTarget) { mutableStateOf(false) }
    var renderedIsDark by remember(renderTarget) { mutableStateOf<Boolean?>(null) }
    var elapsedSec by remember(renderTarget) { mutableFloatStateOf(0f) }
    val latestIsDark by rememberUpdatedState(isDark)

    // Clear stale frame flag when theme flips while off-screen so returning to viewport
    // never flashes the opposite theme's cached WebGL texture.
    LaunchedEffect(isDark, active) {
        if (!active && renderedIsDark != null && renderedIsDark != isDark) {
            hasRenderedFrame = false
        }
    }

    DisposableEffect(gl, shaderHandle) {
        onDispose {
            if (shaderHandle != null) {
                jsDisposeBokehProgram(gl, shaderHandle)
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(renderTarget, shaderHandle, active, isDark, lifecycleOwner) {
        if (shaderHandle == null || !active) return@LaunchedEffect
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val targetSize = renderTarget.size
                if (targetSize.width > 0 && targetSize.height > 0) {
                    val darkForFrame = latestIsDark
                    renderTarget.render {
                        jsDrawBokehFrame(
                            gl = gl,
                            handle = shaderHandle,
                            width = targetSize.width,
                            height = targetSize.height,
                            timeSec = elapsedSec,
                            isDark = darkForFrame,
                        )
                    }
                    renderedIsDark = darkForFrame
                    hasRenderedFrame = true
                }
                delay(40L) // ~25 fps gentle ambient drift, ultra-low GPU overhead
                elapsedSec += 0.04f
            }
        }
    }

    if (shaderHandle != null && hasRenderedFrame && renderedIsDark == isDark) {
        Box(
            modifier = modifier.paint(
                painter = renderTarget.painter,
                contentScale = ContentScale.Crop,
                alpha = if (isDark) 0.85f else 0.72f,
            )
        )
    }
}

/**
 * Connected Material 3 Expressive [ToggleButton] group with shape-morphing
 * leading / middle / trailing corners (`ButtonGroupDefaults.connected*Shapes`).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WdwConnectedToggleGroup(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val isDark = LocalIsDarkTheme.current
    val toggleColors = ToggleButtonDefaults.colors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (isDark) Color.White else MaterialTheme.colorScheme.onSurface,
        checkedContainerColor = wdwBannerFill(isDark),
        checkedContentColor = Color.White,
        disabledContainerColor = wdwDisabledButtonFill(isDark),
        disabledContentColor = wdwDisabledButtonText(isDark),
    )

    Row(
        modifier = modifier
            .focusGroup()
            .onPreviewKeyEvent { keyEvent ->
                if (!enabled || keyEvent.type != KeyEventType.KeyDown || options.size <= 1) {
                    return@onPreviewKeyEvent false
                }
                when (keyEvent.key) {
                    Key.DirectionLeft -> {
                        val prev = (selectedIndex - 1).mod(options.size)
                        onSelect(prev)
                        true
                    }
                    Key.DirectionRight -> {
                        val next = (selectedIndex + 1).mod(options.size)
                        onSelect(next)
                        true
                    }
                    else -> false
                }
            },
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        options.forEachIndexed { index, label ->
            val shapes = when {
                options.size <= 1 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == 0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                index == options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = index == selectedIndex,
                onCheckedChange = { checked ->
                    if (enabled && checked) onSelect(index)
                },
                enabled = enabled,
                shapes = shapes,
                colors = toggleColors,
            ) {
                Text(label)
            }
        }
    }
}

/**
 * Material 3 Expressive [SplitButtonLayout] combining a primary action button
 * with a shape-morphing chevron trigger that opens a contextual [DropdownMenu].
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun WdwSplitActionButton(
    label: String,
    leadingIcon: ImageVector,
    onPrimaryClick: () -> Unit,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    menuContentDescription: String = "More options",
    containerColor: Color = WdwOrangeButton,
    contentColor: Color = Color.White,
    modifier: Modifier = Modifier,
    menuContent: @Composable () -> Unit,
) {
    val buttonColors = ButtonDefaults.buttonColors(
        containerColor = containerColor,
        contentColor = contentColor,
    )
    Box(modifier = modifier) {
        SplitButtonLayout(
            leadingButton = {
                SplitButtonDefaults.LeadingButton(
                    onClick = onPrimaryClick,
                    colors = buttonColors,
                ) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        modifier = Modifier.size(SplitButtonDefaults.LeadingIconSize),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(label)
                }
            },
            trailingButton = {
                SplitButtonDefaults.TrailingButton(
                    checked = menuExpanded,
                    onCheckedChange = onMenuExpandedChange,
                    colors = buttonColors,
                    modifier = Modifier.semantics {
                        stateDescription = if (menuExpanded) "Expanded" else "Collapsed"
                        contentDescription = menuContentDescription
                    },
                ) {
                    val rotation by animateFloatAsState(
                        targetValue = if (menuExpanded) 180f else 0f,
                        label = "splitChevronRotation",
                    )
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.rotate(rotation),
                    )
                }
            },
        )
        DropdownMenu(
            expanded = menuExpanded,
            onDismissRequest = { onMenuExpandedChange(false) },
        ) {
            menuContent()
        }
    }
}
