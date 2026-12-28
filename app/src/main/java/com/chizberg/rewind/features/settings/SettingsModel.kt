package com.chizberg.rewind.features.settings

import com.chizberg.rewind.app.AlertParams
import com.chizberg.rewind.app.Screen
import com.chizberg.rewind.app.errorAlert
import com.chizberg.rewind.core.redux.AsyncEffect
import com.chizberg.rewind.core.redux.Property
import com.chizberg.rewind.core.redux.Reducer
import com.chizberg.rewind.core.redux.Variable
import com.chizberg.rewind.core.util.Haptics
import com.chizberg.rewind.domain.GradientScheme
import com.chizberg.rewind.features.colorization.ColorizationPickerModel
import kotlinx.coroutines.CoroutineScope
import kotlin.coroutines.cancellation.CancellationException

/** The settings screen's reducer. Port of iOS `SettingsViewModel`. */
typealias SettingsModel = Reducer<SettingsViewState, SettingsAction>

/** The settings screen's state. Port of iOS `SettingsViewState`. */
data class SettingsViewState(
    val stored: SettingsState,
    val icon: AppIcon,
    val alert: AlertParams? = null,
)

/**
 * Port of iOS `SettingsViewAction`. `viewInAppStore` has no Android counterpart (there is no store
 * listing to link to — see [makeSettingsViewModel]).
 */
sealed interface SettingsAction {
    data class SetOpenClusterPreviews(
        val value: Boolean,
    ) : SettingsAction

    data class IconSelected(
        val icon: AppIcon,
    ) : SettingsAction

    data class GradientSchemeSelected(
        val scheme: GradientScheme,
    ) : SettingsAction

    sealed interface Alert : SettingsAction {
        data class IconApplicationFailed(
            val error: Throwable,
        ) : Alert

        data object Dismiss : Alert
    }

    data object Contact : SettingsAction

    sealed interface ColorizationPicker : SettingsAction {
        data object Present : ColorizationPicker
    }

    data object OpenRepo : SettingsAction

    data object OpenPrivacyPolicy : SettingsAction

    data object OpenPastVu : SettingsAction

    data object PastVuRules : SettingsAction

    data class IconApplied(
        val icon: AppIcon,
    ) : SettingsAction
}

/** iOS `pastvuCom`, kept next to the actions that open it. */
private const val PASTVU_URL = "https://pastvu.com"

private const val PASTVU_RULES_URL = "https://docs.pastvu.com/en/rules"
private const val CONTACT_URL = "mailto:a.chizberg@proton.me"
private const val REPO_URL = "https://github.com/chizberg/Rewind"
private const val PRIVACY_POLICY_URL =
    "https://github.com/chizberg/Rewind-android/blob/main/privacy.md"

/**
 * Builds the settings reducer. Port of iOS `makeSettingsViewModel`.
 *
 * Each change is applied to the blob as it is persisted *now*, not to the screen's copy: the
 * colorization picker opened from here writes the picked model straight into [settings], and a
 * later toggle written from the stale copy would undo it (iOS mutates the stored value in place,
 * `settings.value.x = …`, which has the same effect).
 *
 * The screen is opened through a factory, so [settings] is read once at construction and the state
 * starts from whatever is persisted right now (iOS builds a fresh `SettingsViewModel` on every
 * `.present` for the same reason). Every state change is mirrored straight back into [settings] —
 * the whole blob, not a field at a time.
 *
 * Divergence: iOS chains `.onStateUpdate { settings.value = $0.stored }` on the model, which is
 * sound there because ARC drops the store together with the screen. Here [scope] is the app-wide
 * `viewModelScope`, and `onStateUpdate` launches a collector that never completes — every `.present`
 * would leave one more of them (and the model it closes over) alive until the process dies, since
 * leaving the tab only drops the reference. So the write happens in the two mutating
 * branches' own `effect { }` instead — the same shape `FavoritesModel` already uses to persist
 * through a [Property], with no lifecycle machinery to get wrong.
 *
 * [haptics] carries iOS's `UISelectionFeedbackGenerator().selectionChanged()`, which it constructs
 * inline in `reduce` on a scheme change; the call sits in the same branch here, wrapped in an
 * `effect { }` as every other side effect in this repo is.
 *
 * None of the link actions checks whether anything can open the URL first — neither does iOS, and
 * there is no failure branch to port. (`mailto:` still needs its own `<queries>` entry in the
 * manifest, or the system hides every mail app from the intent resolver and the tap does nothing.)
 */
@Suppress("TooGenericExceptionCaught")
fun makeSettingsViewModel(
    settings: Property<SettingsState>,
    urlOpener: (String) -> Unit,
    scope: CoroutineScope,
    haptics: Haptics = Haptics.None,
    makeColorizationPicker: () -> ColorizationPickerModel = {
        error("No colorization picker factory was injected")
    },
    pushScreen: (Screen) -> Unit,
    isLastScreen: Variable<Boolean>,
    appIcon: Property<AppIcon>,
): SettingsModel =
    Reducer<SettingsViewState, SettingsAction>(
        initial = SettingsViewState(stored = settings.value, icon = appIcon.value),
        scope = scope,
    ) { state, action, effect, asyncEffect ->
        when (action) {
            is SettingsAction.SetOpenClusterPreviews -> {
                val stored = settings.value.copy(openClusterPreviews = action.value)
                effect { settings.value = stored }
                state.copy(stored = stored)
            }

            is SettingsAction.IconSelected -> {
                asyncEffect(
                    AsyncEffect.perform { send ->
                        try {
                            appIcon.value = action.icon
                            send(SettingsAction.IconApplied(action.icon))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            send(SettingsAction.Alert.IconApplicationFailed(e))
                        }
                    },
                )
                state
            }

            is SettingsAction.GradientSchemeSelected -> {
                val stored = settings.value.copy(gradientScheme = action.scheme)
                effect { haptics.selection() }
                effect { settings.value = stored }
                state.copy(stored = stored)
            }

            SettingsAction.ColorizationPicker.Present -> {
                if (isLastScreen.value) {
                    effect {
                        pushScreen(
                            Screen(Screen.Value.ColorizationPicker(makeColorizationPicker())),
                        )
                    }
                }
                state
            }

            SettingsAction.Contact -> {
                effect { urlOpener(CONTACT_URL) }
                state
            }

            SettingsAction.OpenRepo -> {
                effect { urlOpener(REPO_URL) }
                state
            }

            SettingsAction.OpenPrivacyPolicy -> {
                effect { urlOpener(PRIVACY_POLICY_URL) }
                state
            }

            SettingsAction.OpenPastVu -> {
                effect { urlOpener(PASTVU_URL) }
                state
            }

            SettingsAction.PastVuRules -> {
                effect { urlOpener(PASTVU_RULES_URL) }
                state
            }

            is SettingsAction.Alert.IconApplicationFailed ->
                state.copy(alert = errorAlert("Unable to set icon", action.error))

            SettingsAction.Alert.Dismiss -> state.copy(alert = null)

            is SettingsAction.IconApplied -> {
                effect { haptics.selection() }
                state.copy(icon = action.icon)
            }
        }
    }
