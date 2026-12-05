package com.ashkan.industrial.workflow;

import com.ashkan.industrial.persistence.Database;
import com.ashkan.industrial.security.SecurityContext;
import java.sql.*;
import java.time.Instant;
import java.util.*;

/** Enterprise approval engine with role-aware matrix, delegation and SLA escalation. */
public final class WorkflowRepository {
    public record Workflow(long id,String code,String name,String module,int minSteps,boolean active) {}
    public record Request(long id,String requestNo,String title,String module,String status,String requester,int currentStep,int totalSteps,double amount,String priority,String dueAt,String delegatedTo,boolean escalated) {}
    public record Action(String step,String decision,String actor,String comment,String createdAt) {}
    public record Step(int seq,String roleName,String label,int slaHours,String delegateRole) {}
    private final SecurityContext security;
    public WorkflowRepository(SecurityContext security){this.security=security;}
    private void require(String p){if(!security.can(p))throw new SecurityException("Permission denied: "+p);}

    public List<Workflow> workflows() throws SQLException { require("WORKFLOW_VIEW"); List<Workflow> out=new ArrayList<>();
        try(Connection c=Database.open(); PreparedStatement ps=c.prepareStatement("select id,code,name,module,min_steps,active from wf_workflows order by module,name"); ResultSet rs=ps.executeQuery()){
            while(rs.next()) out.add(new Workflow(rs.getLong(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getInt(5),rs.getInt(6)==1)); }
        return out;
    }
    public List<Step> steps(long workflowId) throws SQLException { require("WORKFLOW_VIEW"); List<Step> out=new ArrayList<>();
        try(Connection c=Database.open(); PreparedStatement p=c.prepareStatement("select seq,role_name,coalesce(label,''),coalesce(sla_hours,24),coalesce(delegate_role,'') from wf_workflow_steps where workflow_id=? and active=1 order by seq")){p.setLong(1,workflowId);try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Step(r.getInt(1),r.getString(2),r.getString(3),r.getInt(4),r.getString(5)));}} return out;
    }
    public void createWorkflow(String code,String name,String module,int steps)throws SQLException{ require("WORKFLOW_MANAGE"); if(code==null||code.isBlank()||name==null||name.isBlank()||steps<1)throw new IllegalArgumentException("اطلاعات Workflow نامعتبر است");
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("insert into wf_workflows(code,name,module,min_steps,active) values(?,?,?,?,1)")){ps.setString(1,code.trim().toUpperCase());ps.setString(2,name.trim());ps.setString(3,module.trim().toUpperCase());ps.setInt(4,steps);ps.executeUpdate();}}
    public void addStep(long workflowId,int seq,String roleName,String label)throws SQLException{addStep(workflowId,seq,roleName,label,24,null);}
    public void addStep(long workflowId,int seq,String roleName,String label,int slaHours,String delegateRole)throws SQLException{ require("WORKFLOW_MANAGE"); if(seq<1||roleName==null||roleName.isBlank()||slaHours<1)throw new IllegalArgumentException("مرحله یا SLA نامعتبر است");
        try(Connection c=Database.open();PreparedStatement ps=c.prepareStatement("insert into wf_workflow_steps(workflow_id,seq,role_name,label,sla_hours,delegate_role,active) values(?,?,?,?,?,?,1)")){ps.setLong(1,workflowId);ps.setInt(2,seq);ps.setString(3,roleName.trim());ps.setString(4,label==null?"":label.trim());ps.setInt(5,slaHours);if(delegateRole==null||delegateRole.isBlank())ps.setNull(6,Types.VARCHAR);else ps.setString(6,delegateRole.trim());ps.executeUpdate();}}

    public void createRequest(String no,String title,String module,String entityType,long entityId,double amount,String description,long workflowId)throws SQLException{ createRequest(no,title,module,entityType,entityId,amount,description,workflowId,"NORMAL"); }
    public void createRequest(String no,String title,String module,String entityType,long entityId,double amount,String description,long workflowId,String priority)throws SQLException{
        require("WORKFLOW_MANAGE"); if(no==null||no.isBlank()||title==null||title.isBlank()||amount<0)throw new IllegalArgumentException("درخواست نامعتبر است");
        try(Connection c=Database.open()){c.setAutoCommit(false);try{
            Step first=null; int steps=0; try(PreparedStatement p=c.prepareStatement("select seq,role_name,coalesce(label,''),coalesce(sla_hours,24),coalesce(delegate_role,'') from wf_workflow_steps where workflow_id=? and active=1 order by seq")){p.setLong(1,workflowId);try(ResultSet r=p.executeQuery()){while(r.next()){if(first==null)first=new Step(r.getInt(1),r.getString(2),r.getString(3),r.getInt(4),r.getString(5));steps++;}}}
            if(first==null)throw new IllegalArgumentException("Workflow فاقد مرحله است");
            String due=Timestamp.from(Instant.now().plusSeconds(first.slaHours()*3600L)).toString();
            try(PreparedStatement p=c.prepareStatement("insert into wf_requests(request_no,title,module,entity_type,entity_id,amount,description,requester,status,current_step,total_steps,workflow_id,priority,due_at,escalated) values(?,?,?,?,?,?,?,?,'PENDING',1,?,?,?,?,0)")){p.setString(1,no.trim());p.setString(2,title.trim());p.setString(3,module.trim().toUpperCase());p.setString(4,entityType.trim().toUpperCase());p.setLong(5,entityId);p.setDouble(6,amount);p.setString(7,description);p.setString(8,security.username());p.setInt(9,steps);p.setLong(10,workflowId);p.setString(11,priority==null?"NORMAL":priority.trim().toUpperCase());p.setString(12,due);p.executeUpdate();}
            c.commit();}catch(Exception e){c.rollback();throw e;}finally{c.setAutoCommit(true);}}
    }

    public List<Request> requests() throws SQLException { require("WORKFLOW_VIEW"); List<Request> out=new ArrayList<>(); String q="select id,request_no,title,module,status,requester,current_step,total_steps,amount,coalesce(priority,'NORMAL'),coalesce(due_at,''),coalesce(delegated_to,''),coalesce(escalated,0) from wf_requests order by id desc";
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement(q);ResultSet r=p.executeQuery()){while(r.next())out.add(new Request(r.getLong(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getInt(7),r.getInt(8),r.getDouble(9),r.getString(10),r.getString(11),r.getString(12),r.getInt(13)==1));}return out;
    }
    public String requiredRole(long requestId)throws SQLException { require("WORKFLOW_VIEW"); try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("select s.role_name from wf_requests q join wf_workflow_steps s on s.workflow_id=q.workflow_id and s.seq=q.current_step where q.id=? and s.active=1")){p.setLong(1,requestId);try(ResultSet r=p.executeQuery()){return r.next()?r.getString(1):"";}} }
    public boolean canAct(long requestId)throws SQLException { if(security.isSuperAdmin())return true; String role=requiredRole(requestId); if(role.isBlank())return false; return userHasRole(role)||delegatedToCurrentUser(requestId); }
    private boolean userHasRole(String role)throws SQLException { try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("select 1 from iam_user_roles ur join iam_roles r on r.id=ur.role_id join iam_users u on u.id=ur.user_id where u.username=? and r.name=? and r.active=1")){p.setString(1,security.username());p.setString(2,role);try(ResultSet r=p.executeQuery()){return r.next();}} }
    private boolean delegatedToCurrentUser(long requestId)throws SQLException { try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("select 1 from wf_requests where id=? and delegated_to=? and status='PENDING'")){p.setLong(1,requestId);p.setString(2,security.username());try(ResultSet r=p.executeQuery()){return r.next();}} }
    public void approve(long requestId,String comment)throws SQLException{require("WORKFLOW_APPROVE");decide(requestId,"APPROVED",comment);}
    public void reject(long requestId,String comment)throws SQLException{require("WORKFLOW_APPROVE");decide(requestId,"REJECTED",comment);}
    private void decide(long id,String decision,String comment)throws SQLException{
        if(!canAct(id))throw new SecurityException("این کاربر نقش لازم برای مرحله جاری را ندارد");
        try(Connection c=Database.open()){c.setAutoCommit(false);try{int step,total;String status;long workflowId;try(PreparedStatement p=c.prepareStatement("select current_step,total_steps,status,workflow_id from wf_requests where id=?")){p.setLong(1,id);try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalArgumentException("درخواست یافت نشد");step=r.getInt(1);total=r.getInt(2);status=r.getString(3);workflowId=r.getLong(4);}}
            if(!"PENDING".equals(status))throw new IllegalStateException("درخواست در وضعیت Pending نیست");
            try(PreparedStatement p=c.prepareStatement("insert into wf_actions(request_id,step,decision,actor,comment) values(?,?,?,?,?)")){p.setLong(1,id);p.setInt(2,step);p.setString(3,decision);p.setString(4,security.username());p.setString(5,comment);p.executeUpdate();}
            String next="APPROVED".equals(decision)&&(step<total)?"PENDING":decision; int nextStep="APPROVED".equals(decision)&&step<total?step+1:step;
            if("APPROVED".equals(decision)&&step<total){Step nextDef=step(workflowId,nextStep);String due=Timestamp.from(Instant.now().plusSeconds(nextDef.slaHours()*3600L)).toString();try(PreparedStatement p=c.prepareStatement("update wf_requests set status=?,current_step=?,due_at=?,delegated_to=NULL,escalated=0,updated_at=CURRENT_TIMESTAMP where id=?")){p.setString(1,next);p.setInt(2,nextStep);p.setString(3,due);p.setLong(4,id);p.executeUpdate();}}
            else {try(PreparedStatement p=c.prepareStatement("update wf_requests set status=?,current_step=?,updated_at=CURRENT_TIMESTAMP where id=?")){p.setString(1,next);p.setInt(2,nextStep);p.setLong(3,id);p.executeUpdate();}}
            c.commit();}catch(Exception e){c.rollback();throw e;}finally{c.setAutoCommit(true);}}
    }
    private Step step(long workflowId,int seq)throws SQLException {try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("select seq,role_name,coalesce(label,''),coalesce(sla_hours,24),coalesce(delegate_role,'') from wf_workflow_steps where workflow_id=? and seq=? and active=1")){p.setLong(1,workflowId);p.setInt(2,seq);try(ResultSet r=p.executeQuery()){if(!r.next())throw new IllegalStateException("مرحله بعدی Workflow یافت نشد");return new Step(r.getInt(1),r.getString(2),r.getString(3),r.getInt(4),r.getString(5));}}}

    public void delegate(long requestId,String username)throws SQLException {require("WORKFLOW_DELEGATE");if(username==null||username.isBlank())throw new IllegalArgumentException("کاربر مقصد الزامی است"); if(!canAct(requestId))throw new SecurityException("فقط نقش مرحله جاری می‌تواند درخواست را واگذار کند");
        try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("update wf_requests set delegated_to=?,updated_at=CURRENT_TIMESTAMP where id=? and status='PENDING'")){p.setString(1,username.trim());p.setLong(2,requestId);if(p.executeUpdate()==0)throw new IllegalStateException("درخواست قابل واگذاری نیست");}}
    public int escalateOverdue() throws SQLException {require("WORKFLOW_ESCALATE");int n=0;try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("update wf_requests set escalated=1,updated_at=CURRENT_TIMESTAMP where status='PENDING' and due_at<CURRENT_TIMESTAMP and escalated=0")){n=p.executeUpdate();}return n;}
    public List<Request> overdue() throws SQLException {require("WORKFLOW_VIEW");List<Request> out=new ArrayList<>();for(Request r:requests())if("PENDING".equals(r.status())&&r.dueAt()!=null&&!r.dueAt().isBlank()&&r.dueAt().compareTo(Timestamp.from(Instant.now()).toString())<0)out.add(r);return out;}
    public List<Action> actions(long requestId)throws SQLException{require("WORKFLOW_VIEW");List<Action> out=new ArrayList<>();try(Connection c=Database.open();PreparedStatement p=c.prepareStatement("select 'مرحله '||step,decision,actor,coalesce(comment,''),created_at from wf_actions where request_id=? order by id")){p.setLong(1,requestId);try(ResultSet r=p.executeQuery()){while(r.next())out.add(new Action(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5)));}}return out;}
}
