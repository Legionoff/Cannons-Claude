#!/bin/bash
# Prints signatures of the classes the mod needs (development aid, lives only on the probe branch)
out=$1; mkdir -p $out
jars=$(find ~/.gradle .gradle -name '*.jar' 2>/dev/null | grep -v sources)
echo "$jars" > $out/jars.txt
> /tmp/index.txt
for j in $jars; do unzip -Z1 $j 2>/dev/null | grep -E '^(net/minecraft|com/mojang|net/fabricmc)/.*\.class$' >> /tmp/index.txt; done
sort -u /tmp/index.txt -o /tmp/index.txt
sed 's/\.class$//' /tmp/index.txt > $out/index.txt
cp=$(echo "$jars" | tr '\n' ':')
while read -r name; do
  [ -z "$name" ] && continue
  matches=$(grep -E "(^|/)${name//\$/\\\$}$" $out/index.txt | tr '/' '.')
  [ -z "$matches" ] && echo "MISSING $name" >> $out/missing.txt && continue
  for m in $matches; do javap -cp "$cp" -protected "$m" >> $out/api.txt 2>>$out/javap.err; done
done < ci/classes.txt
exit 0
