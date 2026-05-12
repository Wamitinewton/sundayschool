package com.newton.sundayschool.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

@Data
public class MpesaStkCallback {

    @JsonProperty("Body")
    private Body body;

    @Data
    public static class Body {
        @JsonProperty("stkCallback")
        private StkCallback stkCallback;
    }

    @Data
    public static class StkCallback {
        @JsonProperty("MerchantRequestID")
        private String merchantRequestId;
        @JsonProperty("CheckoutRequestID")
        private String checkoutRequestId;
        @JsonProperty("ResultCode")
        private int resultCode;
        @JsonProperty("ResultDesc")
        private String resultDesc;
        @JsonProperty("CallbackMetadata")
        private CallbackMetadata callbackMetadata;
    }

    @Data
    public static class CallbackMetadata {
        @JsonProperty("Item")
        private List<MetadataItem> items;
    }

    @Data
    public static class MetadataItem {
        @JsonProperty("Name")
        private String name;
        @JsonProperty("Value")
        private Object value;
    }

    public Object getMetadataValue(String name) {
        if (body == null || body.getStkCallback() == null
                || body.getStkCallback().getCallbackMetadata() == null
                || body.getStkCallback().getCallbackMetadata().getItems() == null) {
            return null;
        }
        return body.getStkCallback().getCallbackMetadata().getItems().stream()
                .filter(i -> name.equals(i.getName()))
                .map(MetadataItem::getValue)
                .findFirst()
                .orElse(null);
    }
}
