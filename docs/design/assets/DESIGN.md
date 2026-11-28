---
name: Cozy Reading Café — Midnight Charcoal & Botanical Sage
colors:
  surface: '#121514'
  surface-dim: '#121514'
  surface-bright: '#343c3a'
  surface-container-lowest: '#0d100f'
  surface-container-low: '#171b1a'
  surface-container: '#1c2120'
  surface-container-high: '#232928'
  surface-container-highest: '#2b3230'
  on-surface: '#ece9e2'
  on-surface-variant: '#b0b9b4'
  inverse-surface: '#ece9e2'
  inverse-on-surface: '#212725'
  outline: '#7a8580'
  outline-variant: '#333c39'
  surface-tint: '#6cc4a6'
  primary: '#6cc4a6'
  on-primary: '#092920'
  primary-container: '#1e4d40'
  on-primary-container: '#d7f5ea'
  inverse-primary: '#226352'
  secondary: '#c9c2b3'
  on-secondary: '#26231c'
  secondary-container: '#36332c'
  on-secondary-container: '#e6e0d3'
  tertiary: '#8ab7b8'
  on-tertiary: '#0e2c2d'
  tertiary-container: '#244647'
  on-tertiary-container: '#ceeef0'
  error: '#ffb4ab'
  on-error: '#690005'
  error-container: '#93000a'
  on-error-container: '#ffdad6'
  background: '#121514'
  on-background: '#ece9e2'
  surface-variant: '#2b3230'
typography:
  display-sm:
    fontFamily: Merriweather
    fontSize: 22px
    fontWeight: '700'
    lineHeight: 28px
    letterSpacing: -0.01em
  headline-md:
    fontFamily: Merriweather
    fontSize: 20px
    fontWeight: '700'
    lineHeight: 26px
  headline-sm:
    fontFamily: Merriweather
    fontSize: 16px
    fontWeight: '700'
    lineHeight: 22px
  body-lg:
    fontFamily: Merriweather
    fontSize: 17px
    fontWeight: '300'
    lineHeight: 28px
  body-md:
    fontFamily: Merriweather
    fontSize: 15px
    fontWeight: '400'
    lineHeight: 24px
  body-sm:
    fontFamily: Merriweather
    fontSize: 13px
    fontWeight: '400'
    lineHeight: 20px
  label-lg:
    fontFamily: Plus Jakarta Sans
    fontSize: 13px
    fontWeight: '600'
    lineHeight: 18px
    letterSpacing: 0.01em
  label-md:
    fontFamily: Plus Jakarta Sans
    fontSize: 11.5px
    fontWeight: '500'
    lineHeight: 15px
    letterSpacing: 0.02em
  label-sm:
    fontFamily: Plus Jakarta Sans
    fontSize: 10px
    fontWeight: '600'
    lineHeight: 13px
    letterSpacing: 0.04em
rounded:
  xs: 3dp
  sm: 6dp
  md: 8dp
  lg: 10dp
  xl: 12dp
---

## Brand & Style
BookIfy evokes a quiet evening **Cozy Reading Café** desk: deep slate-espresso charcoal surfaces (`#121514`), soft oat-linen neutrals (`#ECE9E2` dark / `#F5F3EE` light), and botanical sage (`#6CC4A6` dark / `#226352` light) as the disciplined interactive accent. Brown/leather accents are replaced with crisp architectural charcoal framing and botanical sage highlights that let PDF pages and stationery page flags stand out cleanly.

## Shapes & Density
- Tightened, tailored corner radii (`3dp–12dp`) replace oversized pills across cards, chrome docks, dialogs, and chips.
- Compact button sizing and spacing maximize reading stage and library visibility without sacrificing comfortable `>= 38–48dp` touch targets.

## Navigation & Bookshelf
- **Inline Add PDF**: The primary "Tambah PDF" action sits cleanly as a full-width compact button directly below the search bar in Bookshelf, removing the bottom-right floating FAB so book covers remain unobstructed.

## Annotation & Page-Flag Sticky Notes
- **Arrow Page-Flags**: Compact pointed chevron/arrow index tabs in 5 vivid stationery colors (`Sky Blue`, `Mint Green`, `Lemon Yellow`, `Rose Pink`, `Tangerine Orange`), anchored along the left or right outer margin edge of the book (~40% adhered inside page edge, ~60% protruding gently into the desk margin) and scaled proportionally to page width & height in both 1-page and 2-page views.
- **Title Only + Tap-to-Expand**: Tabs render only the ellipsized title text (no redundant `"CATATAN"` prefix); tapping opens the detail/edit bottom sheet.
- **Drag-to-Add Tray**: Selecting Sticky Note opens a 5-color mini arrow-flag tray above the dock; dragging a colored flag onto the book snaps live to the left or right page edge.
- **Highlighter Sub-Toolbar**: Displays 4 color swatches cleanly alongside 2 stacked horizontal icon+label buttons (`Pilih Teks` above `Coret Manual`) with single-line labels.
