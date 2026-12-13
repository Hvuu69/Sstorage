-- Manual Supabase migration for dealer delivery + disposal outbound flows.
-- Run this script manually in Supabase SQL Editor before deploying the new backend.
BEGIN;

ALTER TABLE public.outbound_receipts
    ADD COLUMN IF NOT EXISTS outbound_type VARCHAR(20),
    ADD COLUMN IF NOT EXISTS disposal_reason VARCHAR(30),
    ADD COLUMN IF NOT EXISTS reviewed_by UUID REFERENCES public.users(id) ON DELETE RESTRICT,
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS review_note TEXT;

UPDATE public.outbound_receipts
SET outbound_type = 'DEALER'
WHERE outbound_type IS NULL;

ALTER TABLE public.outbound_receipts
    ALTER COLUMN outbound_type SET NOT NULL,
    ALTER COLUMN outbound_type SET DEFAULT 'DEALER',
    ALTER COLUMN request_id DROP NOT NULL;

ALTER TABLE public.outbound_receipts
    DROP CONSTRAINT IF EXISTS outbound_receipts_status_check,
    DROP CONSTRAINT IF EXISTS ck_outbound_receipts_type,
    DROP CONSTRAINT IF EXISTS ck_outbound_receipts_disposal_reason,
    DROP CONSTRAINT IF EXISTS ck_outbound_receipts_source,
    DROP CONSTRAINT IF EXISTS ck_outbound_receipts_review;

ALTER TABLE public.outbound_receipts
    ADD CONSTRAINT outbound_receipts_status_check
        CHECK (status IN (
            'DRAFT', 'PENDING_APPROVAL', 'APPROVED',
            'REJECTED', 'CONFIRMED', 'CANCELLED'
        )),
    ADD CONSTRAINT ck_outbound_receipts_type
        CHECK (outbound_type IN ('DEALER', 'DISPOSAL')),
    ADD CONSTRAINT ck_outbound_receipts_disposal_reason
        CHECK (disposal_reason IS NULL OR disposal_reason IN (
            'EXPIRED', 'DAMAGED', 'DESTROYED', 'LOST', 'OTHER'
        )),
    ADD CONSTRAINT ck_outbound_receipts_source
        CHECK (
            (outbound_type = 'DEALER' AND request_id IS NOT NULL AND disposal_reason IS NULL)
            OR
            (outbound_type = 'DISPOSAL' AND request_id IS NULL AND disposal_reason IS NOT NULL)
        ),
    ADD CONSTRAINT ck_outbound_receipts_review
        CHECK (
            outbound_type <> 'DISPOSAL'
            OR status NOT IN ('APPROVED', 'REJECTED', 'CONFIRMED')
            OR (reviewed_by IS NOT NULL AND reviewed_at IS NOT NULL)
        );

DROP INDEX IF EXISTS public.ux_outbound_one_active_per_request;
CREATE UNIQUE INDEX ux_outbound_one_active_per_request
    ON public.outbound_receipts(request_id)
    WHERE request_id IS NOT NULL AND status <> 'CANCELLED';

CREATE INDEX IF NOT EXISTS ix_outbound_receipts_type_status_created
    ON public.outbound_receipts(outbound_type, status, created_at DESC);

COMMIT;
