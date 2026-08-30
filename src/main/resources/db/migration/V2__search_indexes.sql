-- Full-text search support for the task title/description search endpoint.

ALTER TABLE tasks ADD COLUMN search_vector tsvector
    GENERATED ALWAYS AS (
        to_tsvector('english', coalesce(title, '') || ' ' || coalesce(description, ''))
    ) STORED;

CREATE INDEX idx_tasks_search_vector ON tasks USING GIN (search_vector);
