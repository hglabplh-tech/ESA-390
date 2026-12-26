cd /Volumes/INTENSO/all-projects/ESA-390/CMS

for file in *.PLI \
            PLASM.ASSEMBLE \
            PLF77.FORTRAN \
            PLFROMC.C \
            CADD.C \
            COBDEMO.COBOL \
            PAIR.PANEL \
            PLMVS.JCL \
            PLVSE.JCL
do
    [ -f "$file" ] || continue

    printf 'UPLOAD %s %s A TEXT "%s/%s"\n' \
        "${file%.*}" "${file##*.}" "$PWD" "$file"
done | pbcopy