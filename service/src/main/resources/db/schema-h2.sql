create table message_log (
    id bigint generated always as identity primary key,
    direction varchar(8) not null,
    message_name varchar(20) not null,
    msg_id varchar(35) not null,
    uetr uuid,
    created_at timestamp with time zone not null default current_timestamp,
    xml text not null,
    demo_mode boolean not null default false,
    test_mode boolean not null default false,
    constraint message_log_direction check (direction in ('SENT', 'RECEIVED')),
    constraint message_log_unique unique (direction, msg_id)
);
create index message_log_uetr on message_log (uetr);
