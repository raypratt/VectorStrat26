# VectorStrat26

## Project Overview
VectorStrat26 is a **strategy and analysis companion app** to VectorScout26 (the data collection app) for FRC robotics competitions. VectorScout26 collects scouting data via pit/match scouting and generates QR codes; VectorStrat26 displays, analyzes, and supports strategy decisions.

- **Package**: `com.example.vectorstrat26`
- **Target device**: Samsung Galaxy Tab 9 in **landscape mode**
- **Shared specs**: See `C:\Users\ray.pratt\AndroidStudioProjects\SHARED_SPECS.md`

## Tech Stack
- Kotlin + Jetpack Compose + Material 3
- Navigation Compose 2.8.4, ViewModel Compose 2.8.7
- OkHttp 4.12.0, Coil 2.5.0, Gson 2.10.1
- compileSdk 36, minSdk 24, targetSdk 36, Kotlin 2.0.21, AGP 8.13.2

## Data Sources
1. **TBA API** - Match schedules, team lists, team names. API key hardcoded in Constants.kt. Cache schedule per event.
2. **Statbotics API** (https://www.statbotics.io/docs/rest) - EPA data (Auton, TeleOp, EndGame). No API key needed.
3. **Google Sheets (Published CSV)** - Custom scouting stats. URLs follow: `https://docs.google.com/spreadsheets/d/{SHEET_ID}/gviz/tq?tqx=out:csv&sheet={SheetName}`. Sheets: MatchSummary, ActionDetails, PitScout, AutonPath.

## Core Features

### 1. Strategy Board / Field Drawing
- FRC field image background (user will provide cropped image in drawable)
- 6 draggable colored squares (3 red shades, 3 blue shades) labeled with team numbers
- Team numbers auto-populate from match schedule
- Drawing layer for freehand annotations
- Undo, Clear, Save as PDF controls

### 2. Stats Table (side-by-side with field, ~40% width)
- 8 rows: 3 red teams + red total + 3 blue teams + blue total
- Columns: Team Number, Team Name, Auton EPA, TeleOp EPA, EndGame EPA, Total EPA
- Clickable cells for drill-down (Fuel per Shot, Fuel per Load, Climb rate, etc.)

### 3. Pick List
- Alliance selection ranking (to be detailed)

### 4. Other Stats (to be detailed)

## Screen Layout
- **Top bar**: 3 horizontal dropdowns (Event, Focus Team, Match)
- Match dropdown filtered to focus team's matches only
- Main area: Field (~60% width) | Stats Table (~40% width) side-by-side
- Bottom controls: Undo, Clear, Save PDF

## User Preferences
- API key should be hardcoded, not shown in setup UI
- No 2026 event data available yet for testing; use 2024/2025 events
- Field does NOT need to be reversible
- Schedule cached per event (only hits API when switching events)
