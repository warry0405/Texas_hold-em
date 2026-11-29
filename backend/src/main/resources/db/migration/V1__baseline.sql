CREATE TABLE app_user (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(24) NOT NULL,
    username_normalized VARCHAR(24) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    nickname VARCHAR(64) NOT NULL,
    avatar_id VARCHAR(16) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_app_user_username (username_normalized)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE deck_template (
    id BIGINT NOT NULL AUTO_INCREMENT,
    owner_user_id BIGINT NULL,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(600) NULL,
    card_order_json JSON NOT NULL,
    version INT NOT NULL DEFAULT 1,
    deleted_at DATETIME(3) NULL,
    created_at DATETIME(3) NOT NULL,
    updated_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_deck_owner (owner_user_id, deleted_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE game_match (
    id BIGINT NOT NULL AUTO_INCREMENT,
    room_id CHAR(36) NOT NULL,
    room_code CHAR(6) NOT NULL,
    mode VARCHAR(24) NOT NULL,
    status VARCHAR(16) NOT NULL,
    end_reason VARCHAR(24) NULL,
    table_capacity INT NOT NULL,
    initial_total BIGINT NOT NULL,
    winner_seats_json JSON NULL,
    small_blind INT NOT NULL,
    big_blind INT NOT NULL,
    initial_stack INT NOT NULL,
    deck_snapshot_json JSON NULL,
    bot_profile VARCHAR(32) NULL,
    bot_config_json JSON NULL,
    started_at DATETIME(3) NOT NULL,
    ended_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    KEY idx_match_status (status, started_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE match_player (
    id BIGINT NOT NULL AUTO_INCREMENT,
    match_id BIGINT NOT NULL,
    seat INT NOT NULL,
    participant_type VARCHAR(8) NOT NULL,
    user_id BIGINT NULL,
    display_name_snapshot VARCHAR(64) NOT NULL,
    avatar_snapshot VARCHAR(16) NULL,
    current_stack BIGINT NOT NULL,
    cash_out_stack BIGINT NOT NULL DEFAULT 0,
    finish_rank INT NULL,
    eliminated_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_match_seat (match_id, seat),
    KEY idx_player_user (user_id, match_id),
    CONSTRAINT fk_match_player_match FOREIGN KEY (match_id) REFERENCES game_match (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE game_hand (
    id BIGINT NOT NULL AUTO_INCREMENT,
    match_id BIGINT NOT NULL,
    hand_no INT NOT NULL,
    button_seat INT NOT NULL,
    status VARCHAR(16) NOT NULL,
    end_reason VARCHAR(24) NULL,
    start_stacks_json JSON NULL,
    board_json JSON NULL,
    revealed_holes_json JSON NULL,
    result_json JSON NULL,
    started_at DATETIME(3) NOT NULL,
    ended_at DATETIME(3) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_hand_no (match_id, hand_no),
    CONSTRAINT fk_hand_match FOREIGN KEY (match_id) REFERENCES game_match (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE hand_action (
    id BIGINT NOT NULL AUTO_INCREMENT,
    hand_id BIGINT NOT NULL,
    seq INT NOT NULL,
    request_id CHAR(36) NULL,
    turn_id CHAR(36) NULL,
    seat INT NOT NULL,
    street VARCHAR(16) NOT NULL,
    action_type VARCHAR(16) NOT NULL,
    raise_to BIGINT NULL,
    chips_paid BIGINT NOT NULL,
    source VARCHAR(16) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_action_seq (hand_id, seq),
    UNIQUE KEY uk_action_request (hand_id, request_id),
    UNIQUE KEY uk_action_turn (hand_id, turn_id, seat),
    CONSTRAINT fk_action_hand FOREIGN KEY (hand_id) REFERENCES game_hand (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE bot_decision (
    id BIGINT NOT NULL AUTO_INCREMENT,
    hand_id BIGINT NOT NULL,
    turn_id CHAR(36) NOT NULL,
    seat INT NOT NULL,
    bot_profile VARCHAR(32) NOT NULL,
    sample_count INT NOT NULL,
    equity_estimate DECIMAL(7, 6) NULL,
    compute_ms INT NOT NULL,
    fallback_reason VARCHAR(32) NULL,
    chosen_action VARCHAR(16) NOT NULL,
    created_at DATETIME(3) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_bot_decision (hand_id, turn_id, seat),
    CONSTRAINT fk_bot_decision_hand FOREIGN KEY (hand_id) REFERENCES game_hand (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;

CREATE TABLE persistence_operation (
    operation_id CHAR(36) NOT NULL,
    kind VARCHAR(24) NOT NULL,
    match_id BIGINT NULL,
    hand_id BIGINT NULL,
    payload_hash CHAR(64) NOT NULL,
    result_metadata_json JSON NULL,
    committed_at DATETIME(3) NOT NULL,
    PRIMARY KEY (operation_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_0900_ai_ci;
