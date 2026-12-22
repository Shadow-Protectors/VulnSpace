-- Raw pages are never stored. AI retries need a fresh, rate-limited claim for the same draft.
-- The default preserves cached metadata for earlier callers.
drop function if exists public.begin_link_submission(uuid,uuid,text,text,public.content_category);
create or replace function public.begin_link_submission(p_user uuid, p_community uuid, p_url text, p_domain text, p_category public.content_category, p_refresh boolean default false)
returns jsonb language plpgsql security definer set search_path = public as $$
declare item public.content; job public.processing_jobs; kind public.content_type;
begin
  perform pg_advisory_xact_lock(hashtextextended(p_user::text, 0));
  perform pg_advisory_xact_lock(hashtextextended(p_community::text, 1));
  if not exists(select 1 from community_members m join communities c on c.id=m.community_id
    where m.community_id=p_community and m.user_id=p_user and m.status='ACTIVE' and c.status='ACTIVE') then
    return jsonb_build_object('status','FORBIDDEN');
  end if;
  if length(p_url) not between 1 and 2048 then raise exception 'Invalid URL'; end if;
  select * into item from content where community_id=p_community and source_url=p_url and status<>'REMOVED' for update;
  if item.id is not null then
    if item.submitted_by<>p_user or item.status not in ('PROCESSING','PROCESSING_FAILED') then
      return jsonb_build_object('status','DUPLICATE');
    end if;
    if not p_refresh and item.extracted_data->>'state'='READY' and item.status='PROCESSING' then
      return jsonb_build_object('status','READY','content_id',item.id,'metadata',to_jsonb(item));
    end if;
    if exists(select 1 from processing_jobs where content_id=item.id and state='RUNNING' and lease_until>now()) then
      return jsonb_build_object('status','PROCESSING','content_id',item.id);
    end if;
  end if;
  if (select count(*) from processing_jobs where submitted_by=p_user and created_at>now()-interval '1 hour') >= 20
    or (select count(*) from processing_jobs where community_id=p_community and created_at>now()-interval '1 hour') >= 200
    or (select count(*) from processing_jobs where submitted_by=p_user and state='RUNNING' and lease_until>now()) >= 2 then
    return jsonb_build_object('status','RATE_LIMITED');
  end if;
  kind := case when p_category in ('CTF','HACKATHON','INTERNSHIP','CONFERENCE','WORKSHOP') then 'EVENT'::content_type else 'RESOURCE'::content_type end;
  if item.id is null then
    insert into content(community_id,submitted_by,title,source_url,source_domain,category,content_type,status,safety_status)
    values(p_community,p_user,p_domain,p_url,p_domain,p_category,kind,'PROCESSING','UNKNOWN') returning * into item;
  else
    update processing_jobs set state='FAILED',finished_at=now(),error_message='Processing lease expired'
      where content_id=item.id and state='RUNNING';
    update content set status='PROCESSING',safety_status='UNKNOWN',extracted_data='{}',updated_at=now() where id=item.id;
  end if;
  insert into processing_jobs(content_id,community_id,submitted_by,source_url,state,attempts,started_at,lease_until)
    values(item.id,p_community,p_user,p_url,'RUNNING',1,now(),now()+interval '30 seconds') returning * into job;
  return jsonb_build_object('status','CLAIMED','content_id',item.id,'job_id',job.id);
end $$;
revoke all on function public.begin_link_submission(uuid,uuid,text,text,public.content_category,boolean) from public,anon,authenticated;
grant execute on function public.begin_link_submission(uuid,uuid,text,text,public.content_category,boolean) to service_role;
