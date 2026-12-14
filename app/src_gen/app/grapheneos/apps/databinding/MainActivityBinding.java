package app.grapheneos.apps.databinding;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.fragment.app.FragmentContainerView;
import androidx.viewbinding.ViewBinding;
import app.grapheneos.apps.R;
import com.google.android.material.appbar.MaterialToolbar;

public final class MainActivityBinding implements ViewBinding {
    @NonNull private final LinearLayout rootView;
    @NonNull public final FragmentContainerView container;
    @NonNull public final CoordinatorLayout containerCoordinator;
    @NonNull public final MaterialToolbar toolbar;

    private MainActivityBinding(@NonNull LinearLayout rootView) {
        this.rootView = rootView;
        this.container = rootView.findViewById(R.id.container);
        this.containerCoordinator = rootView.findViewById(R.id.container_coordinator);
        this.toolbar = rootView.findViewById(R.id.toolbar);
    }

    @Override
    @NonNull
    public LinearLayout getRoot() {
        return rootView;
    }

    @NonNull
    public static MainActivityBinding inflate(@NonNull LayoutInflater inflater) {
        return inflate(inflater, null, false);
    }

    @NonNull
    public static MainActivityBinding inflate(
            @NonNull LayoutInflater inflater, @Nullable ViewGroup parent, boolean attachToParent) {
        View root = inflater.inflate(R.layout.main_activity, parent, false);
        if (attachToParent && parent != null) {
            parent.addView(root);
        }
        return bind(root);
    }

    @NonNull
    public static MainActivityBinding bind(@NonNull View rootView) {
        return new MainActivityBinding((LinearLayout) rootView);
    }
}
