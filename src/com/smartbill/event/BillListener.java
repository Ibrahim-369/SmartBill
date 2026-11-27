package com.smartbill.event;

/** Observer: notified whenever a bill is generated. */
public interface BillListener {
    void onBillGenerated(BillEvent event);
}
