package dev.jeiguess.fabric.core;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PinyinTableTest {
    @Test
    void buildsFullPinyinAndInitials() {
        PinyinTable table = PinyinTable.of(Map.of(
            0x673A, "ji", 0x68B0, "xie", 0x52A8, "dong", 0x529B, "li",
            0x94BB, "zuan", 0x77F3, "shi", 0x5251, "jian"));
        PinyinForms forms = table.forms("机械动力");
        assertEquals("jixiedongli", forms.full());
        assertEquals("jxdl", forms.initials());
        assertEquals("zuanshijian", table.forms("钻石剑").full());
        assertEquals("zsj", table.forms("钻石剑").initials());
    }

    @Test
    void mixedNamesKeepAsciiWordsAndHanInitials() {
        PinyinTable table = PinyinTable.of(Map.of(0x673A, "ji", 0x68B0, "xie"));
        PinyinForms forms = table.forms("机械 Create 2");
        assertEquals("jixiecreate2", forms.full());
        assertEquals("jxc", forms.initials());
    }

    @Test
    void unknownCharactersAreSkippedRatherThanCrashing() {
        PinyinTable table = PinyinTable.of(Map.of(0x673A, "ji"));
        assertEquals("ji", table.forms("机🙂器").full());
        assertEquals("j", table.forms("机🙂器").initials());
        assertEquals("", PinyinTable.empty().forms("机械").full());
    }

    @Test
    void bundledResourceActuallyContainsRequiredReadings() throws Exception {
        PinyinTable table = PinyinTable.loadBundled();
        assertTrue(table.size() > 20000, "bundled pinyin table should contain common Han characters");
        PinyinForms forms = table.forms("机械动力");
        assertEquals("jixiedongli", forms.full());
        assertEquals("jxdl", forms.initials());
    }
}
