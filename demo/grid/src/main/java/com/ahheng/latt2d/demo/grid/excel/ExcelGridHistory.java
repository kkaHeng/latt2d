package com.ahheng.latt2d.demo.grid.excel;

import java.util.ArrayDeque;

// 工作簿快照历史
final class ExcelGridHistory {

    private final static int LIMIT = 50;

    private final ArrayDeque<ExcelWorkbook> undoStack = new ArrayDeque<>();
    private final ArrayDeque<ExcelWorkbook> redoStack = new ArrayDeque<>();

    void clear() {
        undoStack.clear();
        redoStack.clear();
    }

    boolean canUndo() {
        return !undoStack.isEmpty();
    }

    boolean canRedo() {
        return !redoStack.isEmpty();
    }

    void save(ExcelWorkbook current) {
        push(current.copy());
    }

    void push(ExcelWorkbook snapshot) {
        undoStack.push(snapshot);
        while (undoStack.size() > LIMIT) {
            undoStack.removeLast();
        }
        redoStack.clear();
    }

    ExcelWorkbook undo(ExcelWorkbook current) {
        if (undoStack.isEmpty()) {
            return null;
        }
        redoStack.push(current.copy());
        return undoStack.pop();
    }

    ExcelWorkbook redo(ExcelWorkbook current) {
        if (redoStack.isEmpty()) {
            return null;
        }
        undoStack.push(current.copy());
        return redoStack.pop();
    }

}
