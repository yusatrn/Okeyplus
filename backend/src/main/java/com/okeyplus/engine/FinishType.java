package com.okeyplus.engine;

public enum FinishType {
    NORMAL,            // Standard finish (-101 winner, 1x penalties)
    OKEY_DISCARD,      // Discarded an Okey as final tile (-202 winner, 2x penalties)
    PAIR_FINISH,       // Opened by pairs and finished (-202 winner, 2x penalties)
    ELDEN_FINISH,      // Opened and finished in the same turn (-202 winner, 2x penalties)
    ELDEN_OKEY_FINISH, // Elden + Okey discard (-404 winner, 4x penalties)
    PAIR_OKEY_FINISH,  // Pair finish + Okey discard (-404 winner, 4x penalties)
    DECK_EMPTY         // Center deck ran out, round ends by lowest hand value
}
