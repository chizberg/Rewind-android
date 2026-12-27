package com.chizberg.rewind.features.settings.ui

import android.graphics.drawable.AdaptiveIconDrawable
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.MailOutline
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.chizberg.rewind.R
import com.chizberg.rewind.app.RewindAlert
import com.chizberg.rewind.domain.GradientScheme
import com.chizberg.rewind.features.settings.AppIcon
import com.chizberg.rewind.features.settings.SettingsAction
import com.chizberg.rewind.features.settings.SettingsModel
import com.chizberg.rewind.ui.LocalTabBarInset
import com.chizberg.rewind.ui.toComposeColor

/**
 * The settings screen. Port of iOS `SettingsView`: the cluster-preview switch, the gradient-scheme
 * picker, and the two link sections with their footers and credits — in iOS's own order and with
 * its own labels.
 *
 * Divergences, all previously decided:
 * - **no "View in App Store" row**: there is no Play listing to point at, and iOS's own label says
 *   "App Store". Inventing a URL for an unpublished app — or eight new translations for a
 *   differently-named store — is not a port, so the row is simply left out.
 * - the inset-grouped `List` becomes grouped `surfaceContainer` cards with `labelMedium` headers
 *   and `bodySmall` footers — the M3 rendering of the same structure.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsView(
    model: SettingsModel,
    modifier: Modifier = Modifier,
) {
    val state by model.state.collectAsStateWithLifecycle()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()

    Scaffold(
        contentWindowInsets =
            ScaffoldDefaults.contentWindowInsets.add(
                WindowInsets(bottom = LocalTabBarInset.current),
            ),
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.settings), fontWeight = FontWeight.Bold) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { insets ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    top = insets.calculateTopPadding() + ScreenPadding,
                    bottom = insets.calculateBottomPadding() + ScreenPadding,
                ),
            verticalArrangement = Arrangement.spacedBy(SectionSpacing),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Section(header = R.string.map) {
                    SwitchRow(
                        title = stringResource(R.string.settings_open_cluster_previews),
                        checked = state.stored.openClusterPreviews,
                        onCheckedChange = {
                            model(SettingsAction.SetOpenClusterPreviews(it))
                        },
                    )
                }
            }

            item {
                Section(header = R.string.image_colorization) {
                    LinkRow(
                        title = stringResource(R.string.colorization_model),
                        icon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        onClick = { model(SettingsAction.ColorizationPicker.Present) },
                    )
                }
            }

            item {
                Section(header = R.string.settings_section_app_icon) {
                    IconPicker(
                        selected = state.icon,
                        onSelect = { model(SettingsAction.IconSelected(it)) },
                    )
                }
            }

            item {
                Section(header = R.string.settings_section_gradient_picker) {
                    GradientSchemePicker(
                        selected = state.stored.gradientScheme,
                        onSelect = { model(SettingsAction.GradientSchemeSelected(it)) },
                    )
                }
            }

            item {
                Section(
                    header = R.string.settings_section_pastvu,
                    footer = {
                        // iOS stacks the two sentences as separate lines in the footer's VStack.
                        Column {
                            FooterText(stringResource(R.string.settings_pastvu_api_footer))
                            FooterText(stringResource(R.string.settings_pastvu_thanks_footer))
                        }
                    },
                ) {
                    LinkRow(
                        title = stringResource(R.string.settings_view_pastvu_website),
                        icon = Icons.Rounded.OpenInNew,
                        onClick = { model(SettingsAction.OpenPastVu) },
                    )
                    RowDivider()
                    LinkRow(
                        title = stringResource(R.string.settings_pastvu_rules),
                        icon = Icons.Rounded.OpenInNew,
                        onClick = { model(SettingsAction.PastVuRules) },
                    )
                }
            }

            item {
                Section(
                    header = R.string.settings_section_about,
                    footer = { Credits() },
                ) {
                    LinkRow(
                        title = stringResource(R.string.settings_contact_developer),
                        // A mail affordance, not "open in new": this is an email, not a web page.
                        icon = Icons.Rounded.MailOutline,
                        onClick = { model(SettingsAction.Contact) },
                    )
                    RowDivider()
                    LinkRow(
                        title = stringResource(R.string.settings_view_source_code),
                        icon = Icons.Rounded.OpenInNew,
                        onClick = { model(SettingsAction.OpenRepo) },
                    )
                    RowDivider()
                    LinkRow(
                        title = stringResource(R.string.settings_privacy_policy),
                        icon = Icons.Rounded.OpenInNew,
                        onClick = { model(SettingsAction.OpenPrivacyPolicy) },
                    )
                }
            }
        }
    }

    state.alert?.let { params ->
        RewindAlert(params = params, onDismiss = { model(SettingsAction.Alert.Dismiss) })
    }
}

/**
 * One inset-grouped section: a `labelMedium` header, a rounded `surfaceContainer` card holding the
 * rows, and an optional footer under it. Port of iOS's `Section { } header: { } footer: { }`.
 */
@Composable
private fun Section(
    @StringRes header: Int,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(
        modifier
            .padding(horizontal = ScreenPadding)
            .widthIn(max = MaxContentWidth)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(HeaderGap),
    ) {
        Text(
            text = stringResource(header),
            modifier = Modifier.padding(horizontal = HeaderInset),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            shape = RoundedCornerShape(CardCorner),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column { content() }
        }
        footer?.let {
            Box(Modifier.padding(horizontal = HeaderInset)) { it() }
        }
    }
}

@Composable
private fun FooterText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun RowDivider() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

/**
 * A row that toggles a boolean. The row owns the toggle (`toggleable` with the `Switch` role) and
 * the `Switch` itself takes no callback, so there is one a11y node instead of two. No haptic — iOS
 * plays none here either.
 */
@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
                .padding(horizontal = RowPaddingH, vertical = RowPaddingV),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** A row that opens something outside the app. Port of iOS's borderless `makeButton` rows. */
@Composable
private fun LinkRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = RowPaddingH, vertical = RowPaddingV),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The five schemes as single-choice rows. Port of iOS `gradientSchemePicker`: each row is the whole
 * ramp drawn as a swatch with the scheme's name **on top of it** (bold once selected) — the
 * screen's one recognisable Rewind detail — plus a selection indicator. iOS's
 * `checkmark.circle.fill`/`circle` pair becomes a `RadioButton`, which is what M3 uses for single
 * choice, and the row itself carries the `selectable` semantics so the indicator is not a second
 * tap target.
 *
 * The 1dp `outlineVariant` ring is not decoration: a swatch is the most saturated thing on the
 * screen and the light-ended ramps (Black & White, Warm) otherwise bleed into the card behind them.
 */
@Composable
private fun GradientSchemePicker(
    selected: GradientScheme,
    onSelect: (GradientScheme) -> Unit,
) {
    Column(Modifier.selectableGroup()) {
        GradientScheme.entries.forEach { scheme ->
            val isSelected = scheme == selected
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = isSelected,
                            role = Role.RadioButton,
                            onClick = { onSelect(scheme) },
                        ).padding(horizontal = RowPaddingH, vertical = RowPaddingV),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SwatchGap),
            ) {
                GradientSwatch(
                    scheme = scheme,
                    isSelected = isSelected,
                    modifier = Modifier.weight(1f),
                )
                RadioButton(selected = isSelected, onClick = null)
            }
        }
    }
}

@Composable
private fun IconPicker(
    selected: AppIcon,
    onSelect: (AppIcon) -> Unit,
) {
    val resources = LocalResources.current
    val theme = LocalContext.current.theme
    val highlightShape =
        remember {
            val drawable = ResourcesCompat.getDrawable(resources, R.mipmap.ic_launcher, theme)
            val mask = (drawable as AdaptiveIconDrawable).iconMask.asComposePath()
            GenericShape { size, _ ->
                val bounds = mask.getBounds()
                val scale = size.width / bounds.width
                addPath(mask, -bounds.topLeft)
                transform(Matrix().apply { scale(scale, scale) })
            }
        }
    Row(
        modifier =
            Modifier
                .selectableGroup()
                .horizontalScroll(rememberScrollState())
                .padding(IconPickerPadding),
        horizontalArrangement = Arrangement.spacedBy(IconPickerSpacing),
    ) {
        AppIcon.entries.forEach { icon ->
            IconView(
                icon = icon,
                isSelected = icon == selected,
                highlightShape = highlightShape,
                modifier =
                    Modifier.selectable(
                        selected = icon == selected,
                        role = Role.RadioButton,
                        onClick = { onSelect(icon) },
                    ),
            )
        }
    }
}

@Composable
private fun IconView(
    icon: AppIcon,
    isSelected: Boolean,
    highlightShape: Shape,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val theme = LocalContext.current.theme
    val size = with(LocalDensity.current) { IconPreviewSize.roundToPx() }
    val preview =
        remember(icon, size) {
            requireNotNull(
                ResourcesCompat.getDrawable(resources, icon.preview, theme),
            ).toBitmap(size, size)
                .asImageBitmap()
        }
    val highlight by animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = tween(ICON_ANIMATION_MILLIS),
        label = "iconHighlight",
    )
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier
                    .matchParentSize()
                    .scale(highlight)
                    .background(
                        MaterialTheme.colorScheme.primary,
                        highlightShape,
                    ),
            )
            Image(
                bitmap = preview,
                contentDescription = null,
                modifier = Modifier.padding(IconPreviewPadding).size(IconPreviewSize),
            )
        }
        Text(
            text = stringResource(icon.displayName),
            modifier = Modifier.padding(bottom = IconPreviewPadding),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
        )
    }
}

@get:DrawableRes
private val AppIcon.preview: Int
    get() =
        when (this) {
            AppIcon.RewindSimple -> R.mipmap.ic_launcher
            AppIcon.RewindMap -> R.mipmap.ic_launcher_rewind_map
            AppIcon.PhotoPlenkaSimple -> R.mipmap.ic_launcher_photo_plenka_simple
            AppIcon.PhotoPlenka -> R.mipmap.ic_launcher_photo_plenka
            AppIcon.CameraRoll -> R.mipmap.ic_launcher_camera_roll
        }

@get:StringRes
private val AppIcon.displayName: Int
    get() =
        when (this) {
            AppIcon.RewindSimple -> R.string.app_icon_default
            AppIcon.RewindMap -> R.string.app_icon_map
            AppIcon.PhotoPlenkaSimple -> R.string.app_icon_pins
            AppIcon.PhotoPlenka -> R.string.app_icon_pins_map
            AppIcon.CameraRoll -> R.string.app_icon_camera_roll
        }

/** iOS `GradientSchemeView` + its overlaid title: the whole ramp, left-aligned label over it. */
@Composable
private fun GradientSwatch(
    scheme: GradientScheme,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
) {
    val stops =
        remember(scheme) {
            scheme.value.map { it.position.toFloat() to it.value.toComposeColor() }.toTypedArray()
        }
    // The label sits over the ramp's leading end, so its legibility is decided by that stop — the
    // same `foreground` rule the map's badges use (white unless the tint is light).
    val labelColor = remember(scheme) { scheme.foreground(scheme.value.first().value) }
    val outline = MaterialTheme.colorScheme.outlineVariant
    val shape = RoundedCornerShape(SwatchCorner)
    Box(
        modifier
            .height(SwatchHeight)
            .background(Brush.horizontalGradient(colorStops = stops), shape)
            .border(SwatchBorder, outline, shape)
            .padding(horizontal = SwatchPaddingH),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = scheme.title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
            color = labelColor.toComposeColor(),
        )
    }
}

/**
 * The About footer. Port of iOS's `credits` VStack, markdown links and all: the author, the
 * honourable mentions, then the sign-off. The links are plain [LinkAnnotation.Url]s, opened by the
 * platform's own URI handler — SwiftUI's markdown links behave the same way, so no reducer action
 * carries them.
 */
@Composable
private fun Credits() {
    val linkColor = MaterialTheme.colorScheme.primary
    val madeBy = stringResource(R.string.settings_made_by)
    val withHelp = stringResource(R.string.settings_with_help_from)
    val text =
        remember(linkColor, madeBy, withHelp) {
            val linkStyles =
                TextLinkStyles(
                    style =
                        SpanStyle(
                            color = linkColor,
                            textDecoration = TextDecoration.Underline,
                        ),
                )
            buildAnnotatedString {
                append(madeBy)
                appendContributor(CHIZBERG, linkStyles)
                append("\n")
                append(withHelp)
                HONORABLE_MENTIONS.forEach { contributor ->
                    append("\n")
                    append(BULLET)
                    appendContributor(contributor, linkStyles)
                }
                append("\n\n")
                append(SIGN_OFF)
            }
        }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun AnnotatedString.Builder.appendContributor(
    contributor: Contributor,
    linkStyles: TextLinkStyles,
) {
    withLink(LinkAnnotation.Url(url = contributor.url, styles = linkStyles)) {
        append("@${contributor.username}")
    }
}

/** iOS `Contributor`: a username rendered as a markdown link to [url]. */
private data class Contributor(
    val username: String,
    val url: String,
)

private val CHIZBERG = Contributor("chizberg", "https://github.com/chizberg")

private val HONORABLE_MENTIONS =
    listOf(
        Contributor("lisa.iso", "https://www.instagram.com/l.chizberg"),
        Contributor("dmitriitrif", "https://github.com/dmitriitrif"),
        Contributor("Xelwow", "https://github.com/xelwow"),
    )

// Credits copy that iOS keeps as literals in the view (only "Made by " and "with a little help
// from:" are localized — see the strings file); the rest is punctuation and the sign-off.
private const val BULLET = "• "
private const val SIGN_OFF = "☮️ & ❤️\nRewind\n2026"

private val ScreenPadding = 16.dp
private val SectionSpacing = 24.dp
private val HeaderGap = 8.dp
private val HeaderInset = 12.dp

// A settings card is a "large" M3 container; the swatch keeps the app's 10dp badge corner.
private val CardCorner = 16.dp
private val SwatchCorner = 10.dp
private val SwatchBorder = 1.dp

private val RowPaddingH = 16.dp
private val RowPaddingV = 12.dp
private val SwatchGap = 10.dp
private val SwatchHeight = 36.dp
private val SwatchPaddingH = 10.dp

private val IconPickerPadding = 12.dp
private val IconPickerSpacing = 8.dp
private val IconPreviewSize = 80.dp
private val IconPreviewPadding = 5.dp
private const val ICON_ANIMATION_MILLIS = 300

/** On a wide screen the list stops growing and stays a readable column (foundation's rule). */
private val MaxContentWidth = 640.dp
