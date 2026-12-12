package io.github.willywonka125.SignolegisRPG.chests;

/**
 * What makes a chest refill (data.yml: refill.trigger). OFFERS: for GIVER chests, each time the giver gets new
 * quest offers (once a day), on the owner's next open.
 */
public enum RefillMode { ON_OPEN, TIMER, QUEST, NEVER, OFFERS }
