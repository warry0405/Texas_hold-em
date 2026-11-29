package com.course.holdem.deck;

import java.util.List;

/** Body of PATCH /api/v1/deck-templates/{id}; version guards concurrent edits. */
public record DeckUpdateRequest(String name, String description, List<String> cardOrder, int expectedVersion) { }
