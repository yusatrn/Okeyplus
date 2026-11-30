package com.okeyplus.engine;

public enum MeldType {
    RUN,   // Seri Per: same color, consecutive numbers (min 3)
    GROUP, // Grup Per: same number, distinct colors (3 or 4)
    PAIR   // Çift: two identical tiles (or with Okey)
}
