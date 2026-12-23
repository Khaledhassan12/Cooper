package banzema.productions.cooper.common.app.views;

import banzema.productions.cooper.common.app.models.data.SettingsGroup;
import banzema.productions.cooper.common.app.models.data.Video;
import banzema.productions.cooper.common.app.models.errors.ErrorFragmentData;
import banzema.productions.cooper.common.app.models.data.BrowseSection;
import banzema.productions.cooper.common.app.models.data.VideoGroup;

public interface BrowseView {
    void addSection(int index, BrowseSection section);
    void removeSection(BrowseSection category);
    void removeAllSections();
    void selectSection(int index, boolean focusOnContent);
    void updateSection(VideoGroup group);
    void updateSection(SettingsGroup group);
    void clearSection(BrowseSection section);
    void selectSectionItem(int index);
    void selectSectionItem(Video item);
    void showError(ErrorFragmentData data);
    void showProgressBar(boolean show);
    boolean isProgressBarShowing();
    void focusOnContent();
    boolean isEmpty();
    void updateBadge();

    /**
     * The presenter decided the section's content is fresh enough (within its TTL) and skipped
     * the network refetch — whatever the view is painting for this section IS current. Views
     * with stale-while-revalidate machinery should stand down (no fresh REPLACE is coming).
     */
    default void onSectionContentCurrent(int sectionId) {
    }
}
