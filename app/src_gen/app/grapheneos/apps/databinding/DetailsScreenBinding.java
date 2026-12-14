package app.grapheneos.apps.databinding;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;
import app.grapheneos.apps.R;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textview.MaterialTextView;

public final class DetailsScreenBinding implements ViewBinding {
    @NonNull private final ScrollView rootView;
    @NonNull public final LinearLayout actionBtns;
    @NonNull public final MaterialTextView availableVersion;
    @NonNull public final MaterialTextView availableVersionLabel;
    @NonNull public final MaterialTextView dependenciesLabel;
    @NonNull public final RecyclerView dependenciesList;
    @NonNull public final ScrollView detailsScreenInnerLayout;
    @NonNull public final MaterialTextView installedVersion;
    @NonNull public final MaterialTextView installedVersionLabel;
    @NonNull public final MaterialTextView pkgDescription;
    @NonNull public final MaterialTextView pkgDescriptionLabel;
    @NonNull public final FrameLayout pkgItemHolder;
    @NonNull public final MaterialButton primaryActionBtn;
    @NonNull public final MaterialTextView releaseNotes;
    @NonNull public final MaterialTextView releaseNotesLabel;
    @NonNull public final MaterialButton secondaryActionBtn;

    private DetailsScreenBinding(@NonNull ScrollView rootView) {
        this.rootView = rootView;
        this.actionBtns = rootView.findViewById(R.id.action_btns);
        this.availableVersion = rootView.findViewById(R.id.available_version);
        this.availableVersionLabel = rootView.findViewById(R.id.available_version_label);
        this.dependenciesLabel = rootView.findViewById(R.id.dependencies_label);
        this.dependenciesList = rootView.findViewById(R.id.dependencies_list);
        this.detailsScreenInnerLayout = rootView;
        this.installedVersion = rootView.findViewById(R.id.installed_version);
        this.installedVersionLabel = rootView.findViewById(R.id.installed_version_label);
        this.pkgDescription = rootView.findViewById(R.id.pkg_description);
        this.pkgDescriptionLabel = rootView.findViewById(R.id.pkg_description_label);
        this.pkgItemHolder = rootView.findViewById(R.id.pkg_item_holder);
        this.primaryActionBtn = rootView.findViewById(R.id.primary_action_btn);
        this.releaseNotes = rootView.findViewById(R.id.release_notes);
        this.releaseNotesLabel = rootView.findViewById(R.id.release_notes_label);
        this.secondaryActionBtn = rootView.findViewById(R.id.secondary_action_btn);
    }

    @Override
    @NonNull
    public ScrollView getRoot() {
        return rootView;
    }

    @NonNull
    public static DetailsScreenBinding inflate(@NonNull LayoutInflater inflater) {
        return inflate(inflater, null, false);
    }

    @NonNull
    public static DetailsScreenBinding inflate(
            @NonNull LayoutInflater inflater, @Nullable ViewGroup parent, boolean attachToParent) {
        View root = inflater.inflate(R.layout.details_screen, parent, false);
        if (attachToParent && parent != null) {
            parent.addView(root);
        }
        return bind(root);
    }

    @NonNull
    public static DetailsScreenBinding bind(@NonNull View rootView) {
        return new DetailsScreenBinding((ScrollView) rootView);
    }
}
