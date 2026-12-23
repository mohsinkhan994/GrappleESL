CREATE COLLATION grapple_natural (provider = icu, locale = 'und-u-kn-true-ks-level2');

CREATE INDEX audit_activity_order_idx ON audit_logs(created DESC,id DESC)
    WHERE source IN ('CSV upload','Product create','Product edit');
CREATE INDEX audit_company_order_idx ON audit_logs(company_id,created DESC,id DESC)
    WHERE source IN ('CSV upload','Product create','Product edit');
CREATE INDEX audit_scoped_store_order_idx ON audit_logs(company_id,store_id,created DESC,id DESC)
    WHERE source IN ('CSV upload','Product create','Product edit');
CREATE INDEX audit_catalogue_revision_idx ON audit_logs(company_id,store_id)
    WHERE catalogue_status='applied';
CREATE INDEX audit_open_submission_idx ON audit_logs(company_id,store_id)
    WHERE catalogue_status IN ('pending','review') OR status='Pending' OR processing_status='Processing';
