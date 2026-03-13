package com.example.vectorstrat26.navigation

sealed class Screen(val route: String) {
    object Setup : Screen("setup")
    object Strategy : Screen("strategy")
    object TeamList : Screen("team_list")
    object TeamDetail : Screen("team_detail/{teamNumber}") {
        fun createRoute(teamNumber: Int) = "team_detail/$teamNumber"
    }
    object MatchPreview : Screen("match_preview/{matchNumber}") {
        fun createRoute(matchNumber: Int) = "match_preview/$matchNumber"
    }
    object PickList : Screen("picklist")
}
