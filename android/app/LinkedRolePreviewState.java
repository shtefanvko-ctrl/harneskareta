package org.microcore.genesis.lab;

/** Visual scenario selection only: never an order, consent, role grant or stock mutation. */
final class LinkedRolePreviewState {
    static final int PROPOSED=0,APPROVED=1,DECLINED=2;
    private int repairStage=1,goodsStage=0,scenario=PROPOSED;
    LinkedRolePreviewState(){}
    LinkedRolePreviewState(int[] saved){
        if(saved!=null&&saved.length==3){
            repairStage=OrderTimelinePreview.stage(saved[0]);goodsStage=OrderTimelinePreview.stage(saved[1]);scenario=validScenario(saved[2]);
        }
    }
    static int validScenario(int n){return n>=PROPOSED&&n<=DECLINED?n:PROPOSED;}
    int scenario(){return scenario;}
    void chooseScenario(int n){scenario=validScenario(n);}
    boolean shopVisible(){return scenario==APPROVED;}
    int stage(int role){return role==RoleWorkspacePreview.SHOP?goodsStage:role>=0&&role<3?repairStage:0;}
    void selectStage(int role,int n){
        if(role==RoleWorkspacePreview.SHOP)goodsStage=OrderTimelinePreview.stage(n);
        else if(role>=0&&role<3)repairStage=OrderTimelinePreview.stage(n);
    }
    int[] snapshot(){return new int[]{repairStage,goodsStage,scenario};}
    String status(){
        switch(scenario){case APPROVED:return "Согласован клиентом · резерв не создан";case DECLINED:return "Отклонён клиентом";default:return "Ожидает согласия клиента";}
    }
}
