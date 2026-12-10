# App standards

Rules every screen of this app follows. Keep them minimal and consistent.

## Settings: how inputs are done

Settings is one scrollable screen. Each group has a small section label and, below it, a panel (rounded,
`surfaceContainer` fill, 1dp `outlineVariant` border). Rows inside a panel are separated by `HorizontalDivider`.

| Input | Use for | How |
|---|---|---|
| Pills | 2-3 short options (theme) | One row of equal-width selectable pills, min height 52dp, 16dp corners. Selected = `secondaryContainer` fill, `primary` border and text; unselected = `outlineVariant` border. One tap applies it. |
| Radio rows | 4+ options or long labels (language) | Whole row is `selectable(role = Role.RadioButton)`, min height 64dp, title + optional subtitle, `RadioButton(onClick = null)` at the end. One tap applies it. |
| Switch rows | on/off | Title, subtitle, `Switch` at the end; whole row toggles. |
| Link/action rows | open a dialog or action | Title + subtitle, min height 48dp. |

- Changes apply immediately; there is no Save button.
- Touch targets are at least 48dp. Selection is never shown by colour alone (border, radio or check too).
- All text comes from string resources.

## Language selector

- Section "Language" in Settings, radio rows: **System default** first, then every shipped language.
- Each language is shown in its own name (English, Español, ...), not translated.
- Default is **System default**: the app uses the system language if it ships it, otherwise English.
  English lives in `values/`; each extra language is a `values-xx/` folder.
- Implementation: list the shipped languages in `res/xml/locales_config.xml`, reference it with
  `android:localeConfig` on `<application>`, and apply the choice with
  `AppCompatDelegate.setApplicationLocales(...)` (`LocaleListCompat.getEmptyLocaleList()` = follow system).
  The platform persists the choice, so it is not stored in the app preferences.

## Theme selector

- Section "Theme" in Settings, three pills: **System**, **Light**, **Dark**.
- Default is **System**. Persist the mode (enum `ThemeMode { SYSTEM, LIGHT, DARK }`, default `SYSTEM`).
- `AppTheme(mode)` in `ui/theme/Theme.kt` picks dark when `mode == DARK`, or when `mode == SYSTEM` and
  `isSystemInDarkTheme()`.

## Version and About

- Last item of Settings: a centred text button (min height 48dp), `bodySmall`, `onSurfaceVariant`, reading
  `<app name> v<version name>`.
- Tapping it opens an `AlertDialog` titled **About** with, stacked:
  1. app name (`titleMedium`)
  2. `Version <name> (build <code>)`
  3. the project URL in `primary` colour
- Buttons: **Open link** (confirm; `ACTION_VIEW`, toast if no browser is found), **Copy link** (copies the URL and
  closes), **Cancel**.
- Values come from `R.string.app_name` and `BuildConfig.VERSION_NAME`, `VERSION_CODE`, `APP_URL`; never hard-code them.

## Suggested string keys

`settings_title`, `settings_section_language`, `settings_section_theme`, `language_system`, `theme_system`,
`theme_light`, `theme_dark`, `settings_version` (`%1$s v%2$s`), `about_title`, `about_version`
(`Version %1$s (build %2$d)`), `about_open`, `about_copy`, `about_no_browser`, `action_cancel`.
