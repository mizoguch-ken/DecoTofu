/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.ladders;

import javafx.util.StringConverter;

/**
 *
 * @author mizoguch-ken
 */
public class LadderAddressStringConverter extends StringConverter<String> {

    private String value;

    /**
     *
     */
    public LadderAddressStringConverter() {
        value = "";
    }

    private static boolean hasWhitespace(String s) {
        for (int i = 0, len = s.length(); i < len; i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String toString(String object) {
        if (object != null) {
            object = object.trim();
            if (!object.isEmpty() && !hasWhitespace(object)
                    && !LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX.equals(object)) {
                value = object;
            }
        }
        return value;
    }

    @Override
    public String fromString(String string) {
        if (string != null) {
            string = string.trim();
            if (!string.isEmpty() && !hasWhitespace(string)
                    && !LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX.equals(string)
                    && !LadderNumber.isNumber(string)) {
                if (!(value.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX)
                        ^ string.startsWith(LadderDefaults.LADDER_LOCAL_ADDRESS_PREFIX))) {
                    value = string;
                }
            }
        }
        return value;
    }
}
