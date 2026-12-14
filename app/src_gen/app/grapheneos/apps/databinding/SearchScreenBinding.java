package app.grapheneos.apps.databinding;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;
import app.grapheneos.apps.R;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

public final class SearchScreenBinding implements ViewBinding {
    @NonNull private final ConstraintLayout rootView;
    @NonNull public final RecyclerView appList;
    @NonNull public final Chip pkgSourceGoogle;
    @NonNull public final Chip pkgSourceGrapheneOS;
    @NonNull public final Chip pkgSourceGrapheneOSBuild;
    @NonNull public final Chip pkgSourceGraphiumOS;
    @NonNull public final Chip pkgSourceMirror;
    @NonNull public final ChipGroup pkgSourceFilters;
    @NonNull public final HorizontalScrollView pkgSourceFiltersScroller;
    @NonNull public final TextInputEditText searchInput;
    @NonNull public final TextInputLayout searchInputLayout;

    private SearchScreenBinding(@NonNull ConstraintLayout rootView) {
        this.rootView = rootView;
        this.appList = rootView.findViewById(R.id.app_list);
        this.pkgSourceGoogle = rootView.findViewById(R.id.pkg_source_Google);
        this.pkgSourceGrapheneOS = rootView.findViewById(R.id.pkg_source_GrapheneOS);
        this.pkgSourceGrapheneOSBuild = rootView.findViewById(R.id.pkg_source_GrapheneOS_Build);
        this.pkgSourceGraphiumOS = rootView.findViewById(R.id.pkg_source_GraphiumOS);
        this.pkgSourceMirror = rootView.findViewById(R.id.pkg_source_Mirror);
        this.pkgSourceFilters = rootView.findViewById(R.id.pkg_source_filters);
        this.pkgSourceFiltersScroller = rootView.findViewById(R.id.pkg_source_filters_scroller);
        this.searchInput = rootView.findViewById(R.id.search_input);
        this.searchInputLayout = rootView.findViewById(R.id.search_input_layout);
    }

    @Override
    @NonNull
    public ConstraintLayout getRoot() {
        return rootView;
    }

    @NonNull
    public static SearchScreenBinding inflate(@NonNull LayoutInflater inflater) {
        return inflate(inflater, null, false);
    }

    @NonNull
    public static SearchScreenBinding inflate(
            @NonNull LayoutInflater inflater, @Nullable ViewGroup parent, boolean attachToParent) {
        View root = inflater.inflate(R.layout.search_screen, parent, false);
        if (attachToParent && parent != null) {
            parent.addView(root);
        }
        return bind(root);
    }

    @NonNull
    public static SearchScreenBinding bind(@NonNull View rootView) {
        return new SearchScreenBinding((ConstraintLayout) rootView);
    }
}
