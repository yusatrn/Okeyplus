package com.okeyplus.engine;

public enum FinishType {
    NORMAL,            // Standard finish after having opened previously
    OKEY_DISCARD,      // Discarded an Okey as the final tile (2x penalties, -202 winner)
    PAIR_FINISH,       // Opened by pairs and finished (2x penalties, -202 winner)
    ELDEN_FINISH,      // Opened and finished in the same turn (2x penalties, -202 winner)
    ELDEN_OKEY_FINISH, // Elden + Okey discard (-404 winner, 4x penalties)
    DECK_EMPTY         // Center deck ran out, round ends by lowest hand value
}
