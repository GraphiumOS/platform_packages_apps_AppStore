package app.grapheneos.apps.databinding;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewbinding.ViewBinding;
import app.grapheneos.apps.R;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.textview.MaterialTextView;

public final class PackageListItemBinding implements ViewBinding {
    @NonNull private final MaterialCardView rootView;
    @NonNull public final ImageView pkgIcon;
    @NonNull public final MaterialTextView pkgName;
    @NonNull public final MaterialTextView publisher;
    @NonNull public final Chip releaseTag;
    @NonNull public final MaterialTextView status;

    private PackageListItemBinding(@NonNull MaterialCardView rootView) {
        this.rootView = rootView;
        this.pkgIcon = rootView.findViewById(R.id.pkg_icon);
        this.pkgName = rootView.findViewById(R.id.pkg_name);
        this.publisher = rootView.findViewById(R.id.publisher);
        this.releaseTag = rootView.findViewById(R.id.release_tag);
        this.status = rootView.findViewById(R.id.status);
    }

    @Override
    @NonNull
    public MaterialCardView getRoot() {
        return rootView;
    }

    @NonNull
    public static PackageListItemBinding inflate(@NonNull LayoutInflater inflater) {
        return inflate(inflater, null, false);
    }

    @NonNull
    public static PackageListItemBinding inflate(
            @NonNull LayoutInflater inflater, @Nullable ViewGroup parent, boolean attachToParent) {
        View root = inflater.inflate(R.layout.package_list_item, parent, false);
        if (attachToParent && parent != null) {
            parent.addView(root);
        }
        return bind(root);
    }

    @NonNull
    public static PackageListItemBinding bind(@NonNull View rootView) {
        return new PackageListItemBinding((MaterialCardView) rootView);
    }
}
