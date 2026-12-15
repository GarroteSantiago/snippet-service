-- `compliance` mixed two different things: the result of the lint (a fact about the snippet) and the
-- state of the job that computes it (transient: pending while it runs, failed if it couldn't).
-- Now `compliance` holds only the result (null until the first lint finishes) and the job state has
-- its own column. The API still shows one `compliance` value: the job state while there is one,
-- the result otherwise.
ALTER TABLE snippet ADD COLUMN processing_status varchar(10) NOT NULL DEFAULT 'pending'
    CHECK (processing_status IN ('idle', 'pending', 'failed'));

UPDATE snippet SET processing_status = 'idle' WHERE compliance IN ('compliant', 'not-compliant');
UPDATE snippet SET processing_status = compliance WHERE compliance IN ('pending', 'failed');

ALTER TABLE snippet DROP CONSTRAINT snippet_compliance_check;
ALTER TABLE snippet ALTER COLUMN compliance DROP NOT NULL;
ALTER TABLE snippet ALTER COLUMN compliance DROP DEFAULT;
UPDATE snippet SET compliance = NULL WHERE compliance IN ('pending', 'failed');
ALTER TABLE snippet ADD CONSTRAINT snippet_compliance_check
    CHECK (compliance IN ('not-compliant', 'compliant'));
