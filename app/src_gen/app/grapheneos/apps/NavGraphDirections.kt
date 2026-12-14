package app.grapheneos.apps

import android.os.Bundle
import androidx.navigation.NavDirections

object NavGraphDirections {
    @JvmStatic
    fun actionToDetailsScreen(pkgName: String): NavDirections = object : NavDirections {
        override val actionId: Int = R.id.action_to_details_screen
        override val arguments: Bundle = Bundle().apply {
            putString("pkgName", pkgName)
        }
    }
}
