package com.pycraft.client.script;

import com.pycraft.client.script.param.ParamSchema;
import com.pycraft.client.script.param.SelectParam;

final class ParamLayout {
    static final int HEADING_HEIGHT = 22;
    static final int ROW_HEIGHT = 44;
    static final int ROW_GAP = 4;
    static final int BOTTOM_GAP = 8;
    static final int SELECT_OPTION_HEIGHT = 22;
    static final int SELECT_MENU_PADDING = 3;
    static final int SELECT_MENU_OFFSET = 2;

    static int selectMenuHeight(SelectParam schema) {
        return schema.options().size() * SELECT_OPTION_HEIGHT + SELECT_MENU_PADDING * 2;
    }

    static int extraHeight(ParamSchema schema, boolean dropdownOpen) {
        return dropdownOpen && schema instanceof SelectParam select
                ? SELECT_MENU_OFFSET + selectMenuHeight(select)
                : 0;
    }

    private ParamLayout() {
    }
}
