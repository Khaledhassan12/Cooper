package banzema.productions.cooper.downloads;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import khaled.banzema.productions.cooper.R;
import banzema.productions.cooper.ui.common.LocalizedPickerActivity;

/** COOPER(download-folder): an invisible host for the system folder picker, so any screen can open it. */
public final class DownloadFolderActivity extends LocalizedPickerActivity {
    private static final int REQUEST_TREE = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            return; // the picker is already up
        }
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(pick, REQUEST_TREE);
        } catch (ActivityNotFoundException e) {
            banzema.productions.cooper.ui.common.MobileSnackbar.show(this, R.string.mobile_download_folder_failed);
            finish();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        Uri tree = resultCode == RESULT_OK && data != null ? data.getData() : null;
        if (tree != null) {
            try {
                getContentResolver().takePersistableUriPermission(tree,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                boolean audio = getIntent().getBooleanExtra(DownloadFolder.EXTRA_AUDIO, false);
                DownloadFolder.set(this, audio, tree);
                banzema.productions.cooper.ui.common.MobileSnackbar.show(this, getString(R.string.mobile_download_folder_set, DownloadFolder.label(this, audio)));
            } catch (SecurityException e) {
                banzema.productions.cooper.ui.common.MobileSnackbar.show(this, R.string.mobile_download_folder_failed);
            }
        }
        finish();
    }
}
