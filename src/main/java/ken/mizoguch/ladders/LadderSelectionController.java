package ken.mizoguch.ladders;

import javafx.scene.control.ScrollPane;

/**
 * Manages single-cell and whole-row selection state and auto-scroll viewport positioning on
 * {@link LadderPane}.
 */
final class LadderSelectionController {

    private LadderSelectionController() {
    }

    static void blockChangeSelect(ScrollPane scrollPane, LadderPane pane, LadderGrid grid, boolean isSelectRange) {
        if (pane != null) {
            LadderGrid previousGrid;
            LadderGridPane previousGridPane;

            if (grid != null) {
                LadderGridPane gridPane;

                if (pane.getPreviousGrids().isEmpty()) {
                    gridPane = pane.findGridPane(grid);

                    grid.setSelect(true);
                    gridPane.changeStrokeSelect();
                    if (grid.getBlock() != LadderBlock.CONTENTS) {
                        grid.setSelectRange(false);
                        gridPane.changeBackGroundSelect();
                    }

                    blockChangeView(scrollPane, gridPane);
                    pane.getPreviousGrids().add(grid);
                } else {
                    int index, size;

                    if (isSelectRange) {
                        for (index = 0, size = pane.getPreviousGrids().size(); index < size; index++) {
                            if (pane.getPreviousGrids().get(index).equals(grid)) {
                                pane.getPreviousGrids().remove(index);
                                break;
                            }
                        }

                        if (!grid.isSelect() && !grid.isSelectRange()) {
                            gridPane = pane.findGridPane(grid);
                            grid.setSelect(true);
                            gridPane.changeStrokeSelect();
                            if (grid.getBlock() != LadderBlock.CONTENTS) {
                                grid.setSelectRange(false);
                                gridPane.changeBackGroundSelect();
                            }
                        } else {
                            gridPane = pane.findGridPane(grid);
                            grid.setSelect(grid.isSelectRange());
                            gridPane.changeStrokeSelect();
                            if (grid.getBlock() != LadderBlock.CONTENTS) {
                                grid.setSelectRange(!grid.isSelectRange());
                                gridPane.changeBackGroundSelect();
                            }
                        }

                        if (!pane.getPreviousGrids().isEmpty()) {
                            previousGrid = pane.getPreviousGrids().get(pane.getPreviousGrids().size() - 1);
                            previousGridPane = pane.findGridPane(previousGrid);
                            previousGrid.setSelect(false);
                            previousGridPane.changeStrokeSelect();
                            if (previousGrid.getBlock() != LadderBlock.CONTENTS) {
                                previousGrid.setSelectRange(true);
                                previousGridPane.changeBackGroundSelect();
                            }
                        }

                        blockChangeView(scrollPane, gridPane);
                        pane.getPreviousGrids().add(grid);
                    } else {
                        size = pane.getPreviousGrids().size();
                        if (size == 1) {
                            if (!grid.equals(pane.getPreviousGrids().get(pane.getPreviousGrids().size() - 1))) {
                                gridPane = pane.findGridPane(grid);
                                grid.setSelect(true);
                                gridPane.changeStrokeSelect();
                                if (grid.getBlock() != LadderBlock.CONTENTS) {
                                    grid.setSelectRange(false);
                                    gridPane.changeBackGroundSelect();
                                }

                                previousGrid = pane.getPreviousGrids().get(0);
                                previousGridPane = pane.findGridPane(previousGrid);
                                if (previousGridPane != null) {
                                    previousGrid.setSelect(false);
                                    previousGridPane.changeStrokeSelect();
                                    if (previousGrid.getBlock() != LadderBlock.CONTENTS) {
                                        previousGrid.setSelectRange(false);
                                        previousGridPane.changeBackGroundSelect();
                                    }
                                }

                                blockChangeView(scrollPane, gridPane);
                                pane.getPreviousGrids().set(0, grid);
                            }
                        } else {
                            for (index = 0; index < size; index++) {
                                previousGrid = pane.getPreviousGrids().get(index);
                                if (!grid.equals(previousGrid)) {
                                    previousGridPane = pane.findGridPane(previousGrid);
                                    if (previousGridPane != null) {
                                        previousGrid.setSelect(false);
                                        previousGridPane.changeStrokeSelect();
                                        if (previousGrid.getBlock() != LadderBlock.CONTENTS) {
                                            previousGrid.setSelectRange(false);
                                            previousGridPane.changeBackGroundSelect();
                                        }
                                    }
                                }
                            }
                            pane.getPreviousGrids().clear();

                            gridPane = pane.findGridPane(grid);
                            grid.setSelect(true);
                            gridPane.changeStrokeSelect();
                            if (grid.getBlock() != LadderBlock.CONTENTS) {
                                grid.setSelectRange(false);
                                gridPane.changeBackGroundSelect();
                            }

                            blockChangeView(scrollPane, gridPane);
                            pane.getPreviousGrids().add(grid);
                        }
                    }
                }
            } else {
                if (!pane.getPreviousGrids().isEmpty()) {
                    int index, size;

                    for (index = 0, size = pane.getPreviousGrids().size(); index < size; index++) {
                        previousGrid = pane.getPreviousGrids().get(index);
                        previousGrid.setSelect(false);
                        previousGrid.setSelectRange(false);
                        previousGridPane = pane.findGridPane(previousGrid);
                        if (previousGrid.getBlock() != LadderBlock.CONTENTS) {
                            previousGridPane.changeBackGroundSelect();
                            previousGridPane.changeStrokeSelect();
                        }
                    }
                    pane.getPreviousGrids().clear();
                }
            }
        }
    }

    static void blockChangeSelectRow(ScrollPane scrollPane, LadderPane pane, int rowIndex, LadderGrid grid,
            boolean isSelectRange) {
        if ((pane != null) && (grid != null)) {
            LadderGrid gridBuf, previousGrid;
            LadderGridPane gridPane, previousGridPane;
            int index, size;

            gridBuf = grid;
            if (!pane.getPreviousGrids().isEmpty()) {
                if (isSelectRange) {
                    previousGrid = pane.getPreviousGrids().get(pane.getPreviousGrids().size() - 1);

                    if (!gridBuf.equals(previousGrid)) {
                        previousGridPane = pane.findGridPane(previousGrid);
                        previousGrid.setSelect(false);
                        previousGridPane.changeStrokeSelect();
                        if (previousGrid.getBlock() != LadderBlock.CONTENTS) {
                            previousGrid.setSelectRange(true);
                            previousGridPane.changeBackGroundSelect();
                        }
                    }
                } else {
                    for (index = 0, size = pane.getPreviousGrids().size(); index < size; index++) {
                        previousGrid = pane.getPreviousGrids().get(index);
                        previousGrid.setSelect(false);
                        previousGrid.setSelectRange(false);
                        previousGridPane = pane.findGridPane(previousGrid);
                        if (previousGrid.getBlock() != LadderBlock.CONTENTS) {
                            previousGridPane.changeBackGroundSelect();
                            previousGridPane.changeStrokeSelect();
                        }
                    }
                    pane.getPreviousGrids().clear();
                }
            }

            for (index = 0, size = pane.getPreviousGrids().size(); index < size; index++) {
                if (pane.getPreviousGrids().get(index).equals(gridBuf)) {
                    pane.getPreviousGrids().remove(index);
                    break;
                }
            }

            grid = pane.getLadder().findGrid(0, rowIndex);
            for (index = 1, size = pane.getLadder().getColumn(); index < size; index++) {
                grid = grid.getRightLadderGrid();
                gridPane = pane.findGridPane(grid);
                if ((!grid.equals(gridBuf)) && (!grid.isSelectRange())) {
                    grid.setSelect(false);
                    gridPane.changeStrokeSelect();
                    if (grid.getBlock() != LadderBlock.CONTENTS) {
                        grid.setSelectRange(true);
                        gridPane.changeBackGroundSelect();
                    }

                    if (!grid.isSelect()) {
                        pane.getPreviousGrids().add(grid);
                    }
                }
            }

            gridPane = pane.findGridPane(gridBuf);
            gridBuf.setSelect(true);
            gridPane.changeStrokeSelect();
            if (gridBuf.getBlock() != LadderBlock.CONTENTS) {
                gridBuf.setSelectRange(false);
                gridPane.changeBackGroundSelect();
            }
            blockChangeView(scrollPane, gridPane);
            pane.getPreviousGrids().add(gridBuf);
        }
    }

    private static void blockChangeView(ScrollPane scrollPane, LadderGridPane gridPane) {
        if (scrollPane != null) {
            double viewMinX, viewMinY, viewMaxX, viewMaxY;
            double gridMinX, gridMinY, gridMaxX, gridMaxY;
            double hMin, hSub, contWidth, contHeight;
            double vMin, vSub, viewWidth, viewHeight;

            viewMinX = -scrollPane.getViewportBounds().getMinX();
            viewMinY = -scrollPane.getViewportBounds().getMinY();
            viewMaxX = scrollPane.getViewportBounds().getWidth() + viewMinX;
            viewMaxY = scrollPane.getViewportBounds().getHeight() + viewMinY;

            gridMinX = gridPane.getBoundsInParent().getMinX();
            gridMinY = gridPane.getBoundsInParent().getMinY();
            gridMaxX = gridPane.getBoundsInParent().getMaxX();
            gridMaxY = gridPane.getBoundsInParent().getMaxY();

            if (gridMinX < viewMinX) {
                hMin = scrollPane.getHmin();
                hSub = scrollPane.getHmax() - hMin;
                contWidth = scrollPane.getContent().getLayoutBounds().getWidth();
                viewWidth = scrollPane.getViewportBounds().getWidth();
                if (contWidth > viewWidth) {
                    scrollPane.setHvalue(((gridMinX / (contWidth - viewWidth)) * hSub) + hMin);
                }
            } else if (gridMaxX > viewMaxX) {
                hMin = scrollPane.getHmin();
                hSub = scrollPane.getHmax() - hMin;
                contWidth = scrollPane.getContent().getLayoutBounds().getWidth();
                viewWidth = scrollPane.getViewportBounds().getWidth();
                if (contWidth > viewWidth) {
                    scrollPane.setHvalue((((gridMaxX - viewWidth) / (contWidth - viewWidth)) * hSub) + hMin);
                }
            }

            if (gridMinY < viewMinY) {
                vMin = scrollPane.getVmin();
                vSub = scrollPane.getVmax() - vMin;
                contHeight = scrollPane.getContent().getLayoutBounds().getHeight();
                viewHeight = scrollPane.getViewportBounds().getHeight();
                if (contHeight > viewHeight) {
                    scrollPane.setVvalue(((gridMinY / (contHeight - viewHeight)) * vSub) + vMin);
                }
            } else if (gridMaxY > viewMaxY) {
                vMin = scrollPane.getVmin();
                vSub = scrollPane.getVmax() - vMin;
                contHeight = scrollPane.getContent().getLayoutBounds().getHeight();
                viewHeight = scrollPane.getViewportBounds().getHeight();
                if (contHeight > viewHeight) {
                    scrollPane.setVvalue((((gridMaxY - viewHeight) / (contHeight - viewHeight)) * vSub) + vMin);
                }
            }
        }
    }
}
