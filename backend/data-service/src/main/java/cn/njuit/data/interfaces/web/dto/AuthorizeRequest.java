package cn.njuit.data.interfaces.web.dto;

/**
 * 来源授权登记请求体。
 *
 * <p>实现来源：T023。
 */
public final class AuthorizeRequest {

    private String docRef;

    public String getDocRef() {
        return docRef;
    }

    public void setDocRef(String docRef) {
        this.docRef = docRef;
    }
}
