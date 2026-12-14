package app.grapheneos.apps.ui

import android.os.Bundle
import androidx.navigation.NavArgs
import androidx.navigation.NavDirections
import app.grapheneos.apps.R
import app.grapheneos.apps.core.ErrorTemplate

data class DetailsScreenArgs(val pkgName: String) : NavArgs {
    fun toBundle(): Bundle = Bundle().apply {
        putString("pkgName", pkgName)
    }

    class Builder(private var pkgName: String) {
        fun build(): DetailsScreenArgs = DetailsScreenArgs(pkgName)
    }

    companion object {
        @JvmStatic
        fun fromBundle(bundle: Bundle): DetailsScreenArgs {
            val pkgName = bundle.getString("pkgName")
                ?: throw IllegalArgumentException("Required argument \"pkgName\" is missing")
            return DetailsScreenArgs(pkgName)
        }
    }
}

object DetailsScreenDirections {
    @JvmStatic
    fun actionDetailsScreenToReleaseChannelDialog(pkgName: String): NavDirections =
        object : NavDirections {
            override val actionId: Int = R.id.action_detailsScreen_to_releaseChannelDialog
            override val arguments: Bundle = Bundle().apply {
                putString("pkgName", pkgName)
            }
        }
}

data class ReleaseChannelDialogArgs(val pkgName: String) : NavArgs {
    fun toBundle(): Bundle = Bundle().apply {
        putString("pkgName", pkgName)
    }

    companion object {
        @JvmStatic
        fun fromBundle(bundle: Bundle): ReleaseChannelDialogArgs {
            val pkgName = bundle.getString("pkgName")
                ?: throw IllegalArgumentException("Required argument \"pkgName\" is missing")
            return ReleaseChannelDialogArgs(pkgName)
        }
    }
}

data class ErrorDialogArgs(val template: ErrorTemplate) : NavArgs {
    fun toBundle(): Bundle = Bundle().apply {
        putParcelable("template", template)
    }

    class Builder(private var template: ErrorTemplate) {
        fun build(): ErrorDialogArgs = ErrorDialogArgs(template)
    }

    companion object {
        @JvmStatic
        fun fromBundle(bundle: Bundle): ErrorDialogArgs {
            bundle.classLoader = ErrorDialogArgs::class.java.classLoader
            val template = bundle.getParcelable("template", ErrorTemplate::class.java)
                ?: throw IllegalArgumentException("Required argument \"template\" is missing")
            return ErrorDialogArgs(template)
        }
    }
}
