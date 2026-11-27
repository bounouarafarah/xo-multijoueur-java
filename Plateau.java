public class Plateau {
    private String[][] grille = new String[3][3];

    public Plateau() {
        reset();
    }

    public boolean jouerCoup(int ligne, int col, String symbole) {
        if (ligne < 0 || ligne > 2 || col < 0 || col > 2) {
            return false;
        }
        if (grille[ligne][col].equals("")) {
            grille[ligne][col] = symbole;
            return true;
        }
        return false;
    }

    public boolean estPlein() {
        for (String[] ligne : grille)
            for (String cell : ligne)
                if (cell.equals("")) return false;
        return true;
    }

    public String getGagnant() {
        for (int i = 0; i < 3; i++) {
            if (!grille[i][0].equals("") && grille[i][0].equals(grille[i][1]) && grille[i][1].equals(grille[i][2]))
                return grille[i][0];
            if (!grille[0][i].equals("") && grille[0][i].equals(grille[1][i]) && grille[1][i].equals(grille[2][i]))
                return grille[0][i];
        }

        if (!grille[0][0].equals("") && grille[0][0].equals(grille[1][1]) && grille[1][1].equals(grille[2][2]))
            return grille[0][0];
        if (!grille[0][2].equals("") && grille[0][2].equals(grille[1][1]) && grille[1][1].equals(grille[2][0]))
            return grille[0][2];

        return null;
    }

    public int[][] getPositionsGagnantes() {
        int[][] lines = {
            {0, 0, 0, 1, 0, 2},
            {1, 0, 1, 1, 1, 2},
            {2, 0, 2, 1, 2, 2},
            {0, 0, 1, 0, 2, 0},
            {0, 1, 1, 1, 2, 1},
            {0, 2, 1, 2, 2, 2},
            {0, 0, 1, 1, 2, 2},
            {0, 2, 1, 1, 2, 0}
        };

        for (int[] line : lines) {
            String a = grille[line[0]][line[1]];
            String b = grille[line[2]][line[3]];
            String c = grille[line[4]][line[5]];
            if (!a.equals("") && a.equals(b) && b.equals(c)) {
                return new int[][]{{line[0], line[1]}, {line[2], line[3]}, {line[4], line[5]}};
            }
        }
        return new int[0][0];
    }

    public void reset() {
        for (int i = 0; i < 3; i++)
            for (int j = 0; j < 3; j++)
                grille[i][j] = "";
    }

    public String[][] getGrille() {
        return grille;
    }
}