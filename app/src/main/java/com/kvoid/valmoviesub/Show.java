package com.kvoid.valmoviesub;

import java.util.ArrayList;
import java.util.List;

public class Show {
    public String title;
    public final List<Episode> episodes = new ArrayList<>();

    public Show(String title) {
        this.title = title;
    }
}
