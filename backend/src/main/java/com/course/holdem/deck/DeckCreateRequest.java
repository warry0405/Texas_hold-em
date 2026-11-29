package com.course.holdem.deck;

import java.util.List;

/** Body of POST /api/v1/deck-templates. */
public record DeckCreateRequest(String name, String description, List<String> cardOrder) { }
