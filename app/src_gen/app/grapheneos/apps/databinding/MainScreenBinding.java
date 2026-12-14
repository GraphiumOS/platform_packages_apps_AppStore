package app.grapheneos.apps.databinding;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;
import androidx.viewbinding.ViewBinding;
import app.grapheneos.apps.R;
import com.google.android.material.textview.MaterialTextView;

public final class MainScreenBinding implements ViewBinding {
    @NonNull private final FrameLayout rootView;
    @NonNull public final RecyclerView appList;
    @NonNull public final MaterialTextView placeholderText;
    @NonNull public final SwipeRefreshLayout swipeRefreshContainer;

    private MainScreenBinding(@NonNull FrameLayout rootView) {
        this.rootView = rootView;
        this.appList = rootView.findViewById(R.id.app_list);
        this.placeholderText = rootView.findViewById(R.id.placeholder_text);
        this.swipeRefreshContainer = rootView.findViewById(R.id.swipe_refresh_container);
    }

    @Override
    @NonNull
    public FrameLayout getRoot() {
        return rootView;
    }

    @NonNull
    public static MainScreenBinding inflate(@NonNull LayoutInflater inflater) {
        return inflate(inflater, null, false);
    }

    @NonNull
    public static MainScreenBinding inflate(
            @NonNull LayoutInflater inflater, @Nullable ViewGroup parent, boolean attachToParent) {
        View root = inflater.inflate(R.layout.main_screen, parent, false);
        if (attachToParent && parent != null) {
            parent.addView(root);
        }
        return bind(root);
    }

    @NonNull
    public static MainScreenBinding bind(@NonNull View rootView) {
        return new MainScreenBinding((FrameLayout) rootView);
    }
}
