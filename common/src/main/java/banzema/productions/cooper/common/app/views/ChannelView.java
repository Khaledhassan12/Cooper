package banzema.productions.cooper.common.app.views;

import banzema.productions.cooper.common.app.models.data.VideoGroup;
import banzema.productions.cooper.common.utils.LoadFailure;

public interface ChannelView {
    void update(VideoGroup videoGroup);
    void setPosition(int index);
    void showProgressBar(boolean show);
    void clear();

    /**
     * COOPER(page-load-errors): the channel's first load put nothing on screen. {@code state} is a
     * {@link LoadFailure} constant; the retry is
     * {@link banzema.productions.cooper.common.app.presenters.ChannelPresenter#reload}. If the
     * view still holds rows (a pull-to-refresh that failed), it keeps them. Dismissed by
     * {@link #clear()} and by rows arriving.
     */
    default void showLoadFailure(int state) {
    }

    /**
     * COOPER(page-load-errors): the NEXT page of a section failed. The rows on screen stay; the
     * retry is another {@code onScrollEnd} for the same section, which re-asks for the same page.
     */
    default void showLoadMoreFailure() {
    }
}
