package app.grapheneos.apps.databinding;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.constraintlayout.widget.ConstraintLayout;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewbinding.ViewBinding;
import app.grapheneos.apps.R;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textview.MaterialTextView;

public final class UpdatesScreenBinding implements ViewBinding {
    @NonNull private final ConstraintLayout rootView;
    @NonNull public final MaterialTextView placeholderText;
    @NonNull public final MaterialTextView updateCount;
    @NonNull public final MaterialButton updateOrCancelAll;
    @NonNull public final RecyclerView updatesList;

    private UpdatesScreenBinding(@NonNull ConstraintLayout rootView) {
        this.rootView = rootView;
        this.placeholderText = rootView.findViewById(R.id.placeholder_text);
        this.updateCount = rootView.findViewById(R.id.update_count);
        this.updateOrCancelAll = rootView.findViewById(R.id.update_or_cancel_all);
        this.updatesList = rootView.findViewById(R.id.updates_list);
    }

    @Override
    @NonNull
    public ConstraintLayout getRoot() {
        return rootView;
    }

    @NonNull
    public static UpdatesScreenBinding inflate(@NonNull LayoutInflater inflater) {
        return inflate(inflater, null, false);
    }

    @NonNull
    public static UpdatesScreenBinding inflate(
            @NonNull LayoutInflater inflater, @Nullable ViewGroup parent, boolean attachToParent) {
        View root = inflater.inflate(R.layout.updates_screen, parent, false);
        if (attachToParent && parent != null) {
            parent.addView(root);
        }
        return bind(root);
    }

    @NonNull
    public static UpdatesScreenBinding bind(@NonNull View rootView) {
        return new UpdatesScreenBinding((ConstraintLayout) rootView);
    }
}
