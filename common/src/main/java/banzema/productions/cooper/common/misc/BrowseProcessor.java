package banzema.productions.cooper.common.misc;

import banzema.productions.cooper.common.app.models.data.Video;
import banzema.productions.cooper.common.app.models.data.VideoGroup;

public interface BrowseProcessor {
    interface OnItemReady {
        void onItemReady(Video video);
    }
    void process(VideoGroup videoGroup);
    void dispose();
}
