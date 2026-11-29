package com.course.holdem.room;

/** Body of POST /api/v1/rooms. */
public record CreateRoomRequest(String name, String mode, String visibility,
                                String deckTemplateId, int tableCapacity) { }
